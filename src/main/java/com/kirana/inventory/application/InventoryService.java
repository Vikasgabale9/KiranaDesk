package com.kirana.inventory.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ConflictException;
import com.kirana.common.exception.ResourceNotFoundException;
import com.kirana.common.security.ShopScopeGuard;
import com.kirana.inventory.api.InventoryRequests;
import com.kirana.inventory.api.InventoryResponses;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;

@Service
public class InventoryService {
    private static final BigDecimal ZERO = new BigDecimal("0.000000");
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard scope;
    private final AuditService audit;
    private final TransactionTemplate transactionTemplate;

    public InventoryService(JdbcTemplate jdbc, ShopScopeGuard scope, AuditService audit,
                            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc; this.scope = scope; this.audit = audit;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public InventoryResponses.Balance opening(UUID actor, InventoryRequests.OpeningStockRequest r) {
        UUID shop = scope.requireActiveShopId();
        requireSku(shop, r.skuId());
        String batch = cleanBatch(r.batchNumber(), "OPEN");
        UUID batchId = createBatch(shop,r.skuId(),batch,r.expiryDate(),r.receivedDate(),r.quantity(),"OPENING",null);
        addCostLayer(shop,r.skuId(),"OPENING",batchId,r.quantity(),r.unitCost());
        postMovement(shop,actor,r.skuId(),batchId,"OPENING","IN",r.quantity(),r.unitCost(),"OPENING",batchId,r.reason(),null);
        refreshBalance(shop,r.skuId());
        audit.record(shop,actor,"OPENING_STOCK_RECORDED","INVENTORY_BATCH",batchId,r.reason());
        return balance(shop,r.skuId());
    }

    @Transactional
    public InventoryResponses.Balance adjust(UUID actor, InventoryRequests.AdjustmentRequest r) {
        UUID shop = scope.requireActiveShopId();
        requireSku(shop,r.skuId());
        if (r.increase()) {
            UUID batch = createBatch(shop,r.skuId(),cleanBatch(r.batchNumber(),"ADJ"),r.expiryDate(),
                    LocalDate.now(),r.quantity(),"ADJUSTMENT",null);
            addCostLayer(shop,r.skuId(),"ADJUSTMENT",batch,r.quantity(),r.unitCost());
            postMovement(shop,actor,r.skuId(),batch,"ADJUSTMENT_IN","IN",r.quantity(),r.unitCost(),
                    "ADJUSTMENT",batch,r.reason(),null);
        } else {
            consumeStock(shop,actor,r.skuId(),r.quantity(),"ADJUSTMENT_OUT","ADJUSTMENT",null,r.reason());
        }
        refreshBalance(shop,r.skuId());
        audit.record(shop,actor,"STOCK_ADJUSTED","SKU",r.skuId(),r.reason());
        return balance(shop,r.skuId());
    }

    /**
     * Posting is executed in its own transaction. A failed stock mutation is rolled back first;
     * the FAILED state and failure history are then persisted in a separate transaction.
     */
    public Map<String,Object> postReceipt(UUID actor, InventoryRequests.ReceiptPostingRequest request) {
        UUID shop = scope.requireActiveShopId();
        try {
            return transactionTemplate.execute(status -> postReceiptInTransaction(shop, actor, request));
        } catch (RuntimeException failure) {
            recordPostingFailure(shop, request.goodsReceiptId(), "GOODS_RECEIPT", actor, failure);
            throw failure;
        }
    }

    private Map<String,Object> postReceiptInTransaction(UUID shop, UUID actor,
                                                         InventoryRequests.ReceiptPostingRequest request) {
        Map<String,Object> receipt = one("""
            SELECT gr.id,gr.purchase_order_id,gr.posting_status FROM goods_receipts gr
            WHERE gr.shop_id=? AND gr.id=? FOR UPDATE
            """, shop, request.goodsReceiptId());
        String currentStatus = String.valueOf(receipt.get("posting_status"));
        if ("POSTED".equals(currentStatus)) {
            return Map.of("goodsReceiptId", request.goodsReceiptId(), "postedLines", 0,
                    "status", "POSTED", "alreadyPosted", true);
        }
        jdbc.update("""
            UPDATE goods_receipts SET posting_status='PENDING',posting_attempts=posting_attempts+1,
                posting_failure_reason=NULL,updated_at=now() WHERE shop_id=? AND id=?
            """, shop, request.goodsReceiptId());
        recordPostingEvent(shop, request.goodsReceiptId(), "GOODS_RECEIPT", currentStatus, "PENDING", actor,
                "Inventory posting attempt started.");

        List<Map<String,Object>> lines = jdbc.queryForList("""
            SELECT gri.purchase_order_item_id,gri.accepted_quantity,poi.sku_id,poi.conversion_to_base,
                   cost.landed_cost_per_base_unit,cost.invoiced_base_quantity,
                   COALESCE(posted.posted_base_quantity,0) AS posted_base_quantity
            FROM goods_receipt_items gri
            JOIN purchase_order_items poi ON poi.shop_id=gri.shop_id AND poi.id=gri.purchase_order_item_id
            LEFT JOIN LATERAL (
                SELECT SUM(pii.base_quantity) AS invoiced_base_quantity,
                       SUM(pii.landed_cost_total) / NULLIF(SUM(pii.base_quantity),0) AS landed_cost_per_base_unit
                FROM purchase_invoices pi
                JOIN purchase_invoice_items pii ON pii.shop_id=pi.shop_id AND pii.purchase_invoice_id=pi.id
                WHERE pi.shop_id=poi.shop_id AND pi.purchase_order_id=?
                  AND pii.purchase_order_item_id=poi.id AND pii.sku_id=poi.sku_id
            ) cost ON TRUE
            LEFT JOIN LATERAL (
                SELECT SUM(prev_gri.accepted_quantity * prev_poi.conversion_to_base) AS posted_base_quantity
                FROM goods_receipt_items prev_gri
                JOIN goods_receipts prev_gr ON prev_gr.shop_id=prev_gri.shop_id AND prev_gr.id=prev_gri.goods_receipt_id
                JOIN purchase_order_items prev_poi ON prev_poi.shop_id=prev_gri.shop_id AND prev_poi.id=prev_gri.purchase_order_item_id
                JOIN inventory_receipt_postings prev_post ON prev_post.shop_id=prev_gr.shop_id AND prev_post.goods_receipt_id=prev_gr.id
                WHERE prev_gri.shop_id=poi.shop_id AND prev_poi.id=poi.id
            ) posted ON TRUE
            WHERE gri.shop_id=? AND gri.goods_receipt_id=? AND gri.accepted_quantity>0
            ORDER BY gri.purchase_order_item_id
            """, receipt.get("purchase_order_id"), shop, request.goodsReceiptId());
        if (lines.isEmpty()) throw new ConflictException("No accepted goods exist on this receipt.");
        Map<UUID,InventoryRequests.ReceiptBatch> batchDetails = new HashMap<>();
        for (var batch : request.batches()) {
            if (batchDetails.put(batch.purchaseOrderItemId(), batch) != null)
                throw new IllegalArgumentException("Duplicate batch details for a purchase-order line.");
        }
        Set<UUID> handled = new HashSet<>();
        for (Map<String,Object> line : lines) {
            UUID orderItem = (UUID) line.get("purchase_order_item_id");
            if (!handled.add(orderItem)) throw new ConflictException("Receipt contains duplicate purchase-order lines.");
            BigDecimal accepted = (BigDecimal) line.get("accepted_quantity");
            BigDecimal factor = (BigDecimal) line.get("conversion_to_base");
            BigDecimal quantity = accepted.multiply(factor).setScale(6, RoundingMode.HALF_UP);
            BigDecimal invoicedBase = (BigDecimal) line.get("invoiced_base_quantity");
            BigDecimal previouslyPostedBase = (BigDecimal) line.get("posted_base_quantity");
            BigDecimal cost = (BigDecimal) line.get("landed_cost_per_base_unit");
            if (cost == null || invoicedBase == null || invoicedBase.compareTo(previouslyPostedBase.add(quantity)) < 0)
                throw new ConflictException("Supplier invoice landed cost does not cover the accepted receipt quantity for purchase-order line " + orderItem + ".");
            InventoryRequests.ReceiptBatch detail = batchDetails.get(orderItem);
            if (detail == null) throw new IllegalArgumentException("A batch detail is required for every accepted purchase-order line.");
            UUID sku = (UUID) line.get("sku_id");
            UUID batchId = createBatch(shop, sku, cleanBatch(detail.batchNumber(), "RCV"),
                    detail.expiryDate(), detail.receivedDate(), quantity, "PURCHASE_RECEIPT", request.goodsReceiptId());
            addCostLayer(shop, sku, "PURCHASE_RECEIPT", request.goodsReceiptId(), quantity, cost);
            postMovement(shop, actor, sku, batchId, "PURCHASE_RECEIPT", "IN", quantity, cost,
                    "GOODS_RECEIPT", request.goodsReceiptId(), "Accepted supplier delivery", null);
            refreshBalance(shop, sku);
        }
        if (handled.size() != batchDetails.size())
            throw new IllegalArgumentException("Batch details must match accepted purchase-order lines exactly.");
        jdbc.update("INSERT INTO inventory_receipt_postings(shop_id,goods_receipt_id,posted_by_user_id) VALUES (?,?,?)",
                shop, request.goodsReceiptId(), actor);
        jdbc.update("UPDATE goods_receipts SET posting_status='POSTED',posted_at=now(),posting_failure_reason=NULL,updated_at=now() WHERE shop_id=? AND id=?",
                shop, request.goodsReceiptId());
        recordPostingEvent(shop, request.goodsReceiptId(), "GOODS_RECEIPT", "PENDING", "POSTED", actor,
                "Accepted quantities posted to inventory.");
        audit.record(shop, actor, "GOODS_RECEIPT_POSTED_TO_STOCK", "GOODS_RECEIPT", request.goodsReceiptId(),
                "Accepted quantities posted.");
        return Map.of("goodsReceiptId", request.goodsReceiptId(), "postedLines", handled.size(),
                "status", "POSTED", "alreadyPosted", false);
    }

    public Map<String,Object> postPurchaseReturn(UUID actor, InventoryRequests.ReturnPostingRequest request) {
        UUID shop = scope.requireActiveShopId();
        try {
            return transactionTemplate.execute(status -> postPurchaseReturnInTransaction(shop, actor, request));
        } catch (RuntimeException failure) {
            recordPostingFailure(shop, request.purchaseReturnId(), "SUPPLIER_RETURN", actor, failure);
            throw failure;
        }
    }

    private Map<String,Object> postPurchaseReturnInTransaction(UUID shop, UUID actor,
                                                                InventoryRequests.ReturnPostingRequest request) {
        Map<String,Object> returnRow = one("""
            SELECT id,posting_status FROM purchase_returns WHERE shop_id=? AND id=? FOR UPDATE
            """, shop, request.purchaseReturnId());
        if ("POSTED".equals(String.valueOf(returnRow.get("posting_status"))))
            return Map.of("purchaseReturnId", request.purchaseReturnId(), "status", "POSTED", "alreadyPosted", true);
        jdbc.update("""
            UPDATE purchase_returns SET posting_status='PENDING',posting_attempts=posting_attempts+1,
                posting_failure_reason=NULL,updated_at=now() WHERE shop_id=? AND id=?
            """, shop, request.purchaseReturnId());
        recordPostingEvent(shop, request.purchaseReturnId(), "SUPPLIER_RETURN", String.valueOf(returnRow.get("posting_status")), "PENDING", actor,
                "Supplier-return stock posting attempt started.");

        Map<UUID,InventoryRequests.ReturnBatch> allocations = new HashMap<>();
        for (var item : request.items()) {
            if (allocations.put(item.purchaseReturnItemId(), item) != null)
                throw new IllegalArgumentException("Duplicate batch allocation for a supplier-return line.");
        }
        List<Map<String,Object>> lines = jdbc.queryForList("""
            SELECT pri.id return_item_id,pii.sku_id,pri.base_quantity,pri.quantity
            FROM purchase_return_items pri
            JOIN purchase_invoice_items pii ON pii.shop_id=pri.shop_id AND pii.id=pri.purchase_invoice_item_id
            WHERE pri.shop_id=? AND pri.purchase_return_id=? FOR UPDATE
            """, shop, request.purchaseReturnId());
        if (lines.isEmpty()) throw new ResourceNotFoundException("Purchase return not found.");
        for (Map<String,Object> line : lines) {
            UUID lineId = (UUID) line.get("return_item_id");
            InventoryRequests.ReturnBatch allocation = allocations.get(lineId);
            if (allocation == null) throw new IllegalArgumentException("Every purchase-return line requires a batch allocation.");
            BigDecimal requested = allocation.quantity();
            BigDecimal allowed = (BigDecimal) line.get("base_quantity");
            if (requested.compareTo(allowed) != 0)
                throw new IllegalArgumentException("Batch allocation must equal the returned base quantity for each return line.");
            consumeSpecificBatch(shop, actor, allocation.batchId(), (UUID) line.get("sku_id"), requested,
                    "PURCHASE_RETURN", "PURCHASE_RETURN", request.purchaseReturnId(), "Supplier return dispatched");
        }
        if (allocations.size() != lines.size())
            throw new IllegalArgumentException("Return allocations must match return lines exactly.");
        jdbc.update("INSERT INTO inventory_purchase_return_postings(shop_id,purchase_return_id,posted_by_user_id) VALUES (?,?,?)",
                shop, request.purchaseReturnId(), actor);
        jdbc.update("UPDATE purchase_returns SET posting_status='POSTED',posted_at=now(),posting_failure_reason=NULL,updated_at=now() WHERE shop_id=? AND id=?",
                shop, request.purchaseReturnId());
        // Supplier credit becomes financially effective only after physical stock dispatch commits.
        jdbc.update("""
            UPDATE purchase_invoices pi SET status=CASE
              WHEN COALESCE((SELECT SUM(a.allocated_amount) FROM supplier_payment_allocations a
                             WHERE a.shop_id=pi.shop_id AND a.purchase_invoice_id=pi.id),0)
                 + COALESCE((SELECT SUM(pr.credit_amount) FROM purchase_returns pr
                             WHERE pr.shop_id=pi.shop_id AND pr.purchase_invoice_id=pi.id AND pr.posting_status='POSTED'),0)=0 THEN 'UNPAID'
              WHEN COALESCE((SELECT SUM(a.allocated_amount) FROM supplier_payment_allocations a
                             WHERE a.shop_id=pi.shop_id AND a.purchase_invoice_id=pi.id),0)
                 + COALESCE((SELECT SUM(pr.credit_amount) FROM purchase_returns pr
                             WHERE pr.shop_id=pi.shop_id AND pr.purchase_invoice_id=pi.id AND pr.posting_status='POSTED'),0)>=pi.total_amount THEN 'PAID'
              ELSE 'PARTIALLY_PAID' END, updated_at=now()
            WHERE pi.shop_id=? AND pi.id=(SELECT purchase_invoice_id FROM purchase_returns WHERE shop_id=? AND id=?)
            """, shop, shop, request.purchaseReturnId());
        recordPostingEvent(shop, request.purchaseReturnId(), "SUPPLIER_RETURN", "PENDING", "POSTED", actor,
                "Supplier-return quantities dispatched from inventory.");
        audit.record(shop, actor, "PURCHASE_RETURN_DISPATCHED", "PURCHASE_RETURN", request.purchaseReturnId(),
                "Stock dispatched to supplier.");
        return Map.of("purchaseReturnId", request.purchaseReturnId(), "status", "POSTED", "alreadyPosted", false);
    }

    private void recordPostingFailure(UUID shop, UUID sourceId, String sourceType, UUID actor, RuntimeException failure) {
        // This executes only after the stock transaction has rolled back, so FAILED survives the failure.
        String message = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        if (message.length() > 2000) message = message.substring(0, 2000);
        String table = "GOODS_RECEIPT".equals(sourceType) ? "goods_receipts" : "purchase_returns";
        String finalMessage = message;
        transactionTemplate.execute(status -> {
            int changed = jdbc.update("UPDATE " + table + " SET posting_status='FAILED',posting_attempts=posting_attempts+1,posting_failure_reason=?,updated_at=now() WHERE shop_id=? AND id=? AND posting_status<>'POSTED'",
                    finalMessage, shop, sourceId);
            // A concurrent retry may have committed POSTED after our failed transaction rolled back.
            // Only append FAILED history if this transaction actually transitioned the source row.
            if (changed > 0) {
                jdbc.update("""
                    INSERT INTO inventory_posting_events(shop_id,source_type,source_id,from_status,to_status,actor_user_id,failure_reason)
                    VALUES (?,?,?,'PENDING','FAILED',?,?)
                    """, shop, sourceType, sourceId, actor, finalMessage);
            }
            return null;
        });
    }

    private void recordPostingEvent(UUID shop, UUID sourceId, String sourceType, String fromStatus,
                                    String toStatus, UUID actor, String detail) {
        jdbc.update("""
            INSERT INTO inventory_posting_events(shop_id,source_type,source_id,from_status,to_status,actor_user_id,detail)
            VALUES (?,?,?,?,?,?,?)
            """, shop, sourceType, sourceId, fromStatus, toStatus, actor, detail);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> receiptPostingStatus(UUID receiptId) {
        UUID shop = scope.requireActiveShopId();
        return one("SELECT id AS source_id,posting_status AS status,posting_attempts AS attempts,posting_failure_reason AS failure_reason,posted_at FROM goods_receipts WHERE shop_id=? AND id=?",
                shop, receiptId);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> supplierReturnPostingStatus(UUID returnId) {
        UUID shop = scope.requireActiveShopId();
        return one("SELECT id AS source_id,posting_status AS status,posting_attempts AS attempts,posting_failure_reason AS failure_reason,posted_at FROM purchase_returns WHERE shop_id=? AND id=?",
                shop, returnId);
    }

    @Transactional(readOnly=true)
    public List<InventoryResponses.Balance> balances() {
        UUID shop=scope.requireActiveShopId();
        return jdbc.query("""
            SELECT s.id sku_id,s.sku_code,s.display_name,s.base_unit_code,
                   COALESCE(b.quantity_on_hand,0) qty,COALESCE(b.inventory_value,0) val
            FROM skus s LEFT JOIN inventory_balances b ON b.shop_id=s.shop_id AND b.sku_id=s.id
            WHERE s.shop_id=? ORDER BY s.sku_code
            """,(rs,n)->toBalance(rs),shop);
    }

    @Transactional(readOnly=true)
    public List<InventoryResponses.Batch> batches(UUID skuId) {
        UUID shop=scope.requireActiveShopId(); requireSku(shop,skuId);
        return jdbc.query("""
            SELECT id,sku_id,batch_number,expiry_date,received_date,remaining_quantity
            FROM inventory_batches WHERE shop_id=? AND sku_id=? AND remaining_quantity>0
            ORDER BY expiry_date NULLS LAST,received_date,id
            """,(rs,n)->new InventoryResponses.Batch(rs.getObject("id",UUID.class),rs.getObject("sku_id",UUID.class),
                rs.getString("batch_number"),rs.getObject("expiry_date",LocalDate.class),
                rs.getObject("received_date",LocalDate.class),rs.getBigDecimal("remaining_quantity")),shop,skuId);
    }

    @Transactional(readOnly=true)
    public List<InventoryResponses.Movement> movements(UUID skuId) {
        UUID shop=scope.requireActiveShopId();
        String filter=skuId==null?"":" AND m.sku_id=?";
        Object[] args=skuId==null?new Object[]{shop}:new Object[]{shop,skuId};
        return jdbc.query("""
            SELECT m.*,s.sku_code FROM stock_movements m JOIN skus s ON s.shop_id=m.shop_id AND s.id=m.sku_id
            WHERE m.shop_id=? """+filter+" ORDER BY m.created_at DESC LIMIT 500",
            (rs,n)->new InventoryResponses.Movement(rs.getObject("id",UUID.class),rs.getObject("sku_id",UUID.class),
                rs.getString("sku_code"),rs.getString("movement_type"),rs.getString("direction"),
                rs.getBigDecimal("quantity"),rs.getBigDecimal("unit_cost"),rs.getBigDecimal("total_cost"),
                rs.getString("reference_type"),rs.getObject("reference_id",UUID.class),rs.getString("reason"),
                rs.getTimestamp("created_at").toInstant()),args);
    }

    @Transactional(readOnly=true)
    public List<InventoryResponses.Reconciliation> reconcile() {
        UUID shop=scope.requireActiveShopId();
        return jdbc.query("""
            SELECT s.id,
             COALESCE(b.quantity_on_hand,0) balance_qty,
             COALESCE((SELECT SUM(x.remaining_quantity) FROM inventory_batches x WHERE x.shop_id=s.shop_id AND x.sku_id=s.id),0) batch_qty,
             COALESCE((SELECT SUM(c.remaining_quantity) FROM inventory_cost_layers c WHERE c.shop_id=s.shop_id AND c.sku_id=s.id),0) cost_qty
            FROM skus s LEFT JOIN inventory_balances b ON b.shop_id=s.shop_id AND b.sku_id=s.id
            WHERE s.shop_id=? ORDER BY s.sku_code
            """,(rs,n)->{
                BigDecimal b=rs.getBigDecimal("balance_qty"),p=rs.getBigDecimal("batch_qty"),c=rs.getBigDecimal("cost_qty");
                return new InventoryResponses.Reconciliation(rs.getObject("id",UUID.class),b,p,c,
                    b.compareTo(p)==0 && b.compareTo(c)==0);
            },shop);
    }

    private void consumeStock(UUID shop,UUID actor,UUID sku,BigDecimal qty,String type,String refType,UUID refId,String reason) {
        BigDecimal available=scalar("SELECT COALESCE(quantity_on_hand,0) FROM inventory_balances WHERE shop_id=? AND sku_id=? FOR UPDATE",shop,sku);
        if(available.compareTo(qty)<0) throw new ConflictException("Insufficient stock. Negative inventory is blocked.");
        BigDecimal remaining=qty;
        List<Map<String,Object>> batches=jdbc.queryForList("""
            SELECT id,remaining_quantity FROM inventory_batches WHERE shop_id=? AND sku_id=? AND remaining_quantity>0
            ORDER BY expiry_date NULLS LAST,received_date,id FOR UPDATE
            """,shop,sku);
        for(var b:batches) {
            if(remaining.signum()==0) break;
            BigDecimal take=remaining.min((BigDecimal)b.get("remaining_quantity"));
            UUID batch=(UUID)b.get("id");
            BigDecimal cost=consumeCostLayer(shop,sku,take);
            jdbc.update("UPDATE inventory_batches SET remaining_quantity=remaining_quantity-? WHERE shop_id=? AND id=?",take,shop,batch);
            postMovement(shop,actor,sku,batch,type,"OUT",take,cost,refType,refId,reason,null);
            remaining=remaining.subtract(take);
        }
        if(remaining.signum()>0) throw new ConflictException("Stock batches do not reconcile with the stock balance.");
        refreshBalance(shop,sku);
    }

    private void consumeSpecificBatch(UUID shop,UUID actor,UUID batch,UUID sku,BigDecimal qty,String type,String refType,UUID refId,String reason) {
        Map<String,Object> row=one("SELECT remaining_quantity FROM inventory_batches WHERE shop_id=? AND id=? AND sku_id=? FOR UPDATE",shop,batch,sku);
        BigDecimal available=(BigDecimal)row.get("remaining_quantity");
        if(available.compareTo(qty)<0) throw new ConflictException("Selected batch does not contain enough stock.");
        BigDecimal cost=consumeCostLayer(shop,sku,qty);
        jdbc.update("UPDATE inventory_batches SET remaining_quantity=remaining_quantity-? WHERE shop_id=? AND id=?",qty,shop,batch);
        postMovement(shop,actor,sku,batch,type,"OUT",qty,cost,refType,refId,reason,null);
        refreshBalance(shop,sku);
    }

    private BigDecimal consumeCostLayer(UUID shop,UUID sku,BigDecimal qty) {
        BigDecimal remaining=qty,total=BigDecimal.ZERO;
        List<Map<String,Object>> layers=jdbc.queryForList("""
            SELECT id,remaining_quantity,unit_cost FROM inventory_cost_layers
            WHERE shop_id=? AND sku_id=? AND remaining_quantity>0 ORDER BY created_at,id FOR UPDATE
            """,shop,sku);
        for(var layer:layers) {
            if(remaining.signum()==0) break;
            BigDecimal take=remaining.min((BigDecimal)layer.get("remaining_quantity"));
            BigDecimal cost=(BigDecimal)layer.get("unit_cost");
            jdbc.update("UPDATE inventory_cost_layers SET remaining_quantity=remaining_quantity-? WHERE shop_id=? AND id=?",take,shop,layer.get("id"));
            total=total.add(take.multiply(cost));
            remaining=remaining.subtract(take);
        }
        if(remaining.signum()>0) throw new ConflictException("FIFO cost layers do not reconcile with physical stock.");
        return total.divide(qty,8,RoundingMode.HALF_UP);
    }

    private UUID createBatch(UUID shop,UUID sku,String number,LocalDate expiry,LocalDate received,BigDecimal qty,String source,UUID sourceId) {
        return jdbc.queryForObject("""
            INSERT INTO inventory_batches(shop_id,sku_id,batch_number,expiry_date,received_date,initial_quantity,remaining_quantity,source_type,source_id)
            VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
            """,UUID.class,shop,sku,number,expiry,received,qty,qty,source,sourceId);
    }
    private void addCostLayer(UUID shop,UUID sku,String source,UUID sourceId,BigDecimal qty,BigDecimal cost) {
        jdbc.update("""
            INSERT INTO inventory_cost_layers(shop_id,sku_id,source_type,source_id,original_quantity,remaining_quantity,unit_cost)
            VALUES (?,?,?,?,?,?,?)
            """,shop,sku,source,sourceId,qty,qty,cost);
    }
    private void postMovement(UUID shop,UUID actor,UUID sku,UUID batch,String type,String direction,BigDecimal qty,
                              BigDecimal cost,String refType,UUID refId,String reason,UUID reverses) {
        jdbc.update("""
            INSERT INTO stock_movements(shop_id,sku_id,batch_id,movement_type,direction,quantity,unit_cost,total_cost,
                reference_type,reference_id,reason,reverses_movement_id,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,shop,sku,batch,type,direction,qty,cost,qty.multiply(cost).setScale(4,RoundingMode.HALF_UP),
                refType,refId,reason,reverses,actor);
    }
    private void refreshBalance(UUID shop,UUID sku) {
        jdbc.update("""
            INSERT INTO inventory_balances(shop_id,sku_id,quantity_on_hand,inventory_value)
            SELECT ?,?,COALESCE(SUM(remaining_quantity),0),
                   COALESCE(SUM(remaining_quantity*unit_cost),0)
            FROM inventory_cost_layers WHERE shop_id=? AND sku_id=?
            ON CONFLICT(shop_id,sku_id) DO UPDATE SET
              quantity_on_hand=EXCLUDED.quantity_on_hand,inventory_value=EXCLUDED.inventory_value,updated_at=now()
            """,shop,sku,shop,sku);
    }
    private InventoryResponses.Balance balance(UUID shop,UUID sku) {
        return jdbc.queryForObject("""
            SELECT s.id sku_id,s.sku_code,s.display_name,s.base_unit_code,
                   COALESCE(b.quantity_on_hand,0) qty,COALESCE(b.inventory_value,0) val
            FROM skus s LEFT JOIN inventory_balances b ON b.shop_id=s.shop_id AND b.sku_id=s.id
            WHERE s.shop_id=? AND s.id=?
            """,(rs,n)->toBalance(rs),shop,sku);
    }
    private InventoryResponses.Balance toBalance(ResultSet rs) throws SQLException {
        BigDecimal q=rs.getBigDecimal("qty"),v=rs.getBigDecimal("val");
        return new InventoryResponses.Balance(rs.getObject("sku_id",UUID.class),rs.getString("sku_code"),
            rs.getString("display_name"),rs.getString("base_unit_code"),q,v,
            q.signum()==0?BigDecimal.ZERO:v.divide(q,8,RoundingMode.HALF_UP));
    }
    private void requireSku(UUID shop,UUID sku) {
        if(!exists("SELECT EXISTS(SELECT 1 FROM skus WHERE shop_id=? AND id=? AND status='ACTIVE')",shop,sku))
            throw new ResourceNotFoundException("Active SKU not found.");
    }
    private Map<String,Object> one(String sql,Object...args) {
        List<Map<String,Object>> rows=jdbc.queryForList(sql,args);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Requested inventory resource was not found.");
        return rows.get(0);
    }
    private boolean exists(String sql,Object...args) { return Boolean.TRUE.equals(jdbc.queryForObject(sql,Boolean.class,args)); }
    private BigDecimal scalar(String sql,Object...args) {
        BigDecimal value=jdbc.queryForObject(sql,BigDecimal.class,args); return value==null?ZERO:value;
    }
    private String cleanBatch(String supplied,String prefix) {
        String v=supplied==null?null:supplied.trim();
        return v==null||v.isEmpty()?prefix+"-"+UUID.randomUUID().toString().substring(0,8).toUpperCase():v;
    }
}
