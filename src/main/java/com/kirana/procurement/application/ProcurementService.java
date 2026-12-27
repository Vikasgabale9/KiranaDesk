package com.kirana.procurement.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ConflictException;
import com.kirana.common.exception.ResourceNotFoundException;
import com.kirana.common.security.ShopScopeGuard;
import com.kirana.procurement.api.ProcurementRequests;
import com.kirana.procurement.api.ProcurementResponses;
import com.kirana.procurement.domain.LandedCostCalculator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class ProcurementService {
    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard shopScope;
    private final AuditService audit;

    public ProcurementService(JdbcTemplate jdbc, ShopScopeGuard shopScope, AuditService audit) {
        this.jdbc = jdbc;
        this.shopScope = shopScope;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.SupplierView> listSuppliers(String query, boolean includeArchived) {
        UUID shopId = shopScope.requireActiveShopId();
        String term = query == null ? "" : query.trim();
        if (term.length() > 100) throw new IllegalArgumentException("Search text must not exceed 100 characters.");
        String statusClause = includeArchived ? "" : " AND status = 'ACTIVE'";
        return jdbc.query("""
                SELECT * FROM suppliers
                WHERE shop_id = ? AND lower(name) LIKE lower(?)
                """ + statusClause + " ORDER BY lower(name) LIMIT 200",
                this::supplierRow, shopId, "%" + term + "%");
    }

    @Transactional(readOnly = true)
    public ProcurementResponses.SupplierView getSupplier(UUID supplierId) {
        return requireSupplier(shopScope.requireActiveShopId(), supplierId);
    }

    @Transactional
    public ProcurementResponses.SupplierView createSupplier(UUID actorId, ProcurementRequests.SupplierRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        String name = request.name().trim();
        String phone = normalizePhone(request.phone());
        if (phone != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM suppliers WHERE shop_id=? AND phone=? AND status='ACTIVE')",
                Boolean.class, shopId, phone))) {
            throw new ConflictException("An active supplier with this phone number already exists.");
        }
        UUID id = jdbc.queryForObject("""
                INSERT INTO suppliers(shop_id,name,contact_person,phone,email,address,gstin,notes,created_by_user_id)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
                """, UUID.class, shopId, name, blankToNull(request.contactPerson()), phone,
                blankToNull(request.email()), blankToNull(request.address()), blankToNull(request.gstin()),
                blankToNull(request.notes()), actorId);
        audit.record(shopId, actorId, "SUPPLIER_CREATED", "SUPPLIER", id, name);
        return requireSupplier(shopId, id);
    }

    @Transactional
    public ProcurementResponses.SupplierView updateSupplier(
            UUID actorId, UUID supplierId, ProcurementRequests.SupplierRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        ProcurementResponses.SupplierView existing = requireSupplierForUpdate(shopId, supplierId);
        if (!"ACTIVE".equals(existing.status())) throw new ConflictException("Archived suppliers cannot be edited.");
        String phone = normalizePhone(request.phone());
        if (phone != null && Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM suppliers
                WHERE shop_id=? AND phone=? AND id<>? AND status='ACTIVE')
                """, Boolean.class, shopId, phone, supplierId))) {
            throw new ConflictException("An active supplier with this phone number already exists.");
        }
        jdbc.update("""
                UPDATE suppliers SET name=?,contact_person=?,phone=?,email=?,address=?,gstin=?,notes=?,updated_at=now()
                WHERE shop_id=? AND id=?
                """, request.name().trim(), blankToNull(request.contactPerson()), phone,
                blankToNull(request.email()), blankToNull(request.address()), blankToNull(request.gstin()),
                blankToNull(request.notes()), shopId, supplierId);
        audit.record(shopId, actorId, "SUPPLIER_UPDATED", "SUPPLIER", supplierId, request.name().trim());
        return requireSupplier(shopId, supplierId);
    }

    @Transactional
    public void archiveSupplier(UUID actorId, UUID supplierId) {
        UUID shopId = shopScope.requireActiveShopId();
        ProcurementResponses.SupplierView supplier = requireSupplierForUpdate(shopId, supplierId);
        if ("ARCHIVED".equals(supplier.status())) return;
        BigDecimal outstanding = scalar("""
                SELECT GREATEST(COALESCE(SUM(pi.total_amount),0)
                       - COALESCE((SELECT SUM(a.allocated_amount) FROM supplier_payment_allocations a
                                   JOIN supplier_payments p ON p.id=a.supplier_payment_id AND p.shop_id=a.shop_id
                                   WHERE a.shop_id=? AND p.supplier_id=?),0)
                       - COALESCE((SELECT SUM(pr.credit_amount) FROM purchase_returns pr
                                   WHERE pr.shop_id=? AND pr.supplier_id=? AND pr.posting_status='POSTED'),0),0)
                FROM purchase_invoices pi
                WHERE pi.shop_id=? AND pi.supplier_id=?
                """, shopId, supplierId, shopId, supplierId, shopId, supplierId);
        Integer openOrders = jdbc.queryForObject("""
                SELECT COUNT(*) FROM purchase_orders
                WHERE shop_id=? AND supplier_id=? AND status IN ('DRAFT','ORDERED','PARTIALLY_RECEIVED')
                """, Integer.class, shopId, supplierId);
        BigDecimal unallocatedAdvances = scalar("""
                SELECT COALESCE(SUM(p.amount),0)-COALESCE(SUM(a.allocated),0)
                FROM supplier_payments p
                LEFT JOIN (SELECT supplier_payment_id,SUM(allocated_amount) allocated
                           FROM supplier_payment_allocations WHERE shop_id=? GROUP BY supplier_payment_id) a
                  ON a.supplier_payment_id=p.id
                WHERE p.shop_id=? AND p.supplier_id=?
                """, shopId, shopId, supplierId).max(ZERO);
        BigDecimal supplierCreditBalance = scalar("""
                SELECT GREATEST(
                  COALESCE((SELECT SUM(a.allocated_amount) FROM supplier_payment_allocations a
                            JOIN supplier_payments p ON p.id=a.supplier_payment_id AND p.shop_id=a.shop_id
                            WHERE a.shop_id=? AND p.supplier_id=?),0)
                  + COALESCE((SELECT SUM(credit_amount) FROM purchase_returns
                              WHERE shop_id=? AND supplier_id=? AND posting_status='POSTED'),0)
                  - COALESCE((SELECT SUM(total_amount) FROM purchase_invoices
                              WHERE shop_id=? AND supplier_id=?),0),0)
                """, shopId,supplierId,shopId,supplierId,shopId,supplierId);
        if (outstanding.signum() > 0 || unallocatedAdvances.signum() > 0
                || supplierCreditBalance.signum() > 0 || openOrders != null && openOrders > 0) {
            throw new ConflictException("Supplier cannot be archived while payable balances, advances or open purchase orders remain.");
        }
        jdbc.update("UPDATE suppliers SET status='ARCHIVED',updated_at=now() WHERE shop_id=? AND id=?",
                shopId, supplierId);
        audit.record(shopId, actorId, "SUPPLIER_ARCHIVED", "SUPPLIER", supplierId, supplier.name());
    }

    @Transactional
    public ProcurementResponses.PurchaseOrderView createPurchaseOrder(
            UUID actorId, ProcurementRequests.CreatePurchaseOrderRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        ProcurementResponses.SupplierView supplier = requireSupplierForUpdate(shopId, request.supplierId());
        if (!"ACTIVE".equals(supplier.status())) throw new ConflictException("Purchases cannot be created for an archived supplier.");
        Set<UUID> skuIds = new HashSet<>();
        for (var item : request.items()) {
            if (!skuIds.add(item.skuId())) throw new IllegalArgumentException("A SKU may appear only once in a purchase order.");
            requireSkuAndConversion(shopId, item.skuId(), item.unitCode());
        }
        String number = generatedNumber("PO");
        UUID orderId = jdbc.queryForObject("""
                INSERT INTO purchase_orders(shop_id,supplier_id,order_number,status,expected_date,notes,created_by_user_id)
                VALUES (?,?,?,'DRAFT',?,?,?) RETURNING id
                """, UUID.class, shopId, request.supplierId(), number,
                request.expectedDate(), blankToNull(request.notes()), actorId);
        for (var item : request.items()) {
            SkuSnapshot sku = requireSkuAndConversion(shopId, item.skuId(), item.unitCode());
            jdbc.update("""
                    INSERT INTO purchase_order_items(
                      shop_id,purchase_order_id,sku_id,sku_code_snapshot,sku_name_snapshot,
                      unit_code,conversion_to_base,ordered_quantity,quoted_unit_price)
                    VALUES (?,?,?,?,?,?,?,?,?)
                    """, shopId, orderId, sku.id(), sku.code(), sku.name(), sku.unitCode(),
                    sku.factor(), item.quantity(), item.quotedUnitPrice());
        }
        audit.record(shopId, actorId, "PURCHASE_ORDER_CREATED", "PURCHASE_ORDER", orderId, number);
        return requirePurchaseOrder(shopId, orderId);
    }

    @Transactional
    public ProcurementResponses.PurchaseOrderView placePurchaseOrder(UUID actorId, UUID orderId) {
        UUID shopId = shopScope.requireActiveShopId();
        Map<String,Object> order = requireOrderRow(shopId, orderId, true);
        if (!"DRAFT".equals(order.get("status"))) throw new ConflictException("Only draft purchase orders can be placed.");
        jdbc.update("UPDATE purchase_orders SET status='ORDERED',ordered_at=now(),updated_at=now() WHERE shop_id=? AND id=?",
                shopId, orderId);
        audit.record(shopId, actorId, "PURCHASE_ORDER_PLACED", "PURCHASE_ORDER", orderId, String.valueOf(order.get("order_number")));
        return requirePurchaseOrder(shopId, orderId);
    }

    @Transactional
    public ProcurementResponses.PurchaseOrderView cancelPurchaseOrder(UUID actorId, UUID orderId) {
        UUID shopId = shopScope.requireActiveShopId();
        Map<String,Object> order = requireOrderRow(shopId, orderId, true);
        String status = String.valueOf(order.get("status"));
        if ("CANCELLED".equals(status)) return requirePurchaseOrder(shopId, orderId);
        if ("RECEIVED".equals(status)) throw new ConflictException("A fully received purchase order cannot be cancelled.");
        if (!List.of("DRAFT","ORDERED","PARTIALLY_RECEIVED").contains(status)) {
            throw new ConflictException("This purchase order cannot be cancelled.");
        }
        jdbc.update("UPDATE purchase_orders SET status='CANCELLED',updated_at=now() WHERE shop_id=? AND id=?", shopId, orderId);
        audit.record(shopId, actorId, "PURCHASE_ORDER_CANCELLED", "PURCHASE_ORDER", orderId, String.valueOf(order.get("order_number")));
        return requirePurchaseOrder(shopId, orderId);
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.PurchaseOrderView> listPurchaseOrders(UUID supplierId) {
        UUID shopId = shopScope.requireActiveShopId();
        if (supplierId != null) requireSupplier(shopId, supplierId);
        List<UUID> ids = supplierId == null
                ? jdbc.query("SELECT id FROM purchase_orders WHERE shop_id=? ORDER BY created_at DESC LIMIT 200",
                    (rs, n) -> rs.getObject(1, UUID.class), shopId)
                : jdbc.query("SELECT id FROM purchase_orders WHERE shop_id=? AND supplier_id=? ORDER BY created_at DESC LIMIT 200",
                    (rs, n) -> rs.getObject(1, UUID.class), shopId, supplierId);
        return ids.stream().map(id -> requirePurchaseOrder(shopId, id)).toList();
    }

    @Transactional(readOnly = true)
    public ProcurementResponses.PurchaseOrderView getPurchaseOrder(UUID orderId) {
        return requirePurchaseOrder(shopScope.requireActiveShopId(), orderId);
    }

    @Transactional
    public ProcurementResponses.GoodsReceiptView receiveGoods(
            UUID actorId, UUID orderId, ProcurementRequests.CreateGoodsReceiptRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        Map<String,Object> order = requireOrderRow(shopId, orderId, true);
        String status = String.valueOf(order.get("status"));
        if (!List.of("ORDERED","PARTIALLY_RECEIVED").contains(status)) {
            throw new ConflictException("Goods can only be received against an ordered purchase order.");
        }
        Set<UUID> seen = new HashSet<>();
        for (var line : request.items()) {
            if (!seen.add(line.purchaseOrderItemId())) throw new IllegalArgumentException("A purchase order item may appear only once per receipt.");
            if (line.acceptedQuantity().add(line.rejectedQuantity()).signum() <= 0) {
                throw new IllegalArgumentException("Each receipt line must contain accepted or rejected quantity.");
            }
            if (line.rejectedQuantity().signum() > 0 && (line.rejectionReason() == null || line.rejectionReason().isBlank())) {
                throw new IllegalArgumentException("A rejection reason is required for rejected goods.");
            }
            List<Map<String,Object>> itemRows = jdbc.query("""
                    SELECT id,ordered_quantity,accepted_quantity FROM purchase_order_items
                    WHERE shop_id=? AND purchase_order_id=? AND id=? FOR UPDATE
                    """, (rs,n) -> rowMap(rs), shopId, orderId, line.purchaseOrderItemId());
            if (itemRows.isEmpty()) throw new ResourceNotFoundException("Purchase order item");
            Map<String,Object> item = itemRows.get(0);
            BigDecimal ordered = (BigDecimal) item.get("ordered_quantity");
            BigDecimal accepted = (BigDecimal) item.get("accepted_quantity");
            BigDecimal outstanding = ordered.subtract(accepted);
            BigDecimal deliveredThisReceipt = line.acceptedQuantity().add(line.rejectedQuantity());
            if (deliveredThisReceipt.compareTo(outstanding) > 0) {
                throw new ConflictException("Delivered quantity exceeds the outstanding ordered quantity.");
            }
        }
        String receiptNumber = generatedNumber("GRN");
        UUID receiptId = jdbc.queryForObject("""
                INSERT INTO goods_receipts(shop_id,purchase_order_id,receipt_number,notes,received_by_user_id)
                VALUES (?,?,?,?,?) RETURNING id
                """, UUID.class, shopId, orderId, receiptNumber, blankToNull(request.notes()), actorId);
        for (var line : request.items()) {
            jdbc.update("""
                    UPDATE purchase_order_items
                    SET accepted_quantity=accepted_quantity+?,rejected_quantity=rejected_quantity+?
                    WHERE shop_id=? AND purchase_order_id=? AND id=?
                    """, line.acceptedQuantity(), line.rejectedQuantity(), shopId, orderId, line.purchaseOrderItemId());
            jdbc.update("""
                    INSERT INTO goods_receipt_items(shop_id,goods_receipt_id,purchase_order_item_id,
                      accepted_quantity,rejected_quantity,rejection_reason)
                    VALUES (?,?,?,?,?,?)
                    """, shopId, receiptId, line.purchaseOrderItemId(), line.acceptedQuantity(),
                    line.rejectedQuantity(), blankToNull(line.rejectionReason()));
        }
        Integer outstandingLines = jdbc.queryForObject("""
                SELECT COUNT(*) FROM purchase_order_items
                WHERE shop_id=? AND purchase_order_id=? AND accepted_quantity < ordered_quantity
                """, Integer.class, shopId, orderId);
        String newStatus = outstandingLines != null && outstandingLines == 0 ? "RECEIVED" : "PARTIALLY_RECEIVED";
        jdbc.update("UPDATE purchase_orders SET status=?,updated_at=now() WHERE shop_id=? AND id=?",
                newStatus, shopId, orderId);
        audit.record(shopId, actorId, "GOODS_RECEIVED", "GOODS_RECEIPT", receiptId, receiptNumber);
        return requireGoodsReceipt(shopId, receiptId);
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.GoodsReceiptView> listGoodsReceipts(UUID orderId) {
        UUID shopId = shopScope.requireActiveShopId();
        requirePurchaseOrder(shopId, orderId);
        List<UUID> ids = jdbc.query("""
                SELECT id FROM goods_receipts WHERE shop_id=? AND purchase_order_id=?
                ORDER BY received_at DESC
                """, (rs, n) -> rs.getObject(1, UUID.class), shopId, orderId);
        return ids.stream().map(id -> requireGoodsReceipt(shopId, id)).toList();
    }

    @Transactional
    public ProcurementResponses.PurchaseInvoiceView createPurchaseInvoice(
            UUID actorId, ProcurementRequests.CreatePurchaseInvoiceRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        ProcurementResponses.SupplierView supplier = requireSupplierForUpdate(shopId, request.supplierId());
        if (!"ACTIVE".equals(supplier.status())) throw new ConflictException("Invoices cannot be recorded for an archived supplier.");
        if (request.dueDate() != null && request.dueDate().isBefore(request.invoiceDate())) {
            throw new IllegalArgumentException("Due date cannot be earlier than invoice date.");
        }
        if (request.purchaseOrderId() != null) {
            Map<String,Object> order = requireOrderRow(shopId, request.purchaseOrderId(), false);
            if (!request.supplierId().equals(order.get("supplier_id"))) {
                throw new IllegalArgumentException("Purchase order and invoice supplier must match.");
            }
            if ("CANCELLED".equals(order.get("status"))) throw new ConflictException("An invoice cannot be linked to a cancelled purchase order.");
        }
        List<PreparedInvoiceLine> prepared = new ArrayList<>();
        BigDecimal subtotal = ZERO, discounts = ZERO, taxTotal = ZERO, allocationBasis = ZERO;
        for (var line : request.items()) {
            UUID purchaseOrderItemId = null;
            if (request.purchaseOrderId() != null) {
                List<UUID> orderItemIds = jdbc.query("""
                        SELECT id FROM purchase_order_items
                        WHERE shop_id=? AND purchase_order_id=? AND sku_id=?
                        """, (rs,n) -> rs.getObject(1,UUID.class),
                        shopId, request.purchaseOrderId(), line.skuId());
                if (orderItemIds.isEmpty()) {
                    throw new IllegalArgumentException("Every invoice SKU must exist on the linked purchase order.");
                }
                purchaseOrderItemId = orderItemIds.get(0);
            }
            SkuSnapshot sku = requireSkuAndConversion(shopId, line.skuId(), line.unitCode());
            BigDecimal gross = line.quantity().multiply(line.unitPrice()).setScale(4, RoundingMode.HALF_UP);
            if (line.discountAmount().compareTo(gross) > 0) {
                throw new IllegalArgumentException("A line discount cannot exceed its gross amount.");
            }
            BigDecimal net = gross.subtract(line.discountAmount());
            BigDecimal baseQty = line.quantity().multiply(sku.factor()).setScale(6, RoundingMode.HALF_UP);
            if (baseQty.signum() <= 0) throw new IllegalArgumentException("Converted base quantity must be greater than zero.");
            prepared.add(new PreparedInvoiceLine(sku, purchaseOrderItemId, line, gross, net, baseQty));
            subtotal = subtotal.add(gross);
            discounts = discounts.add(line.discountAmount());
            taxTotal = taxTotal.add(line.taxAmount());
            allocationBasis = allocationBasis.add(net);
        }
        BigDecimal additional = request.additionalCharges();
        BigDecimal total = subtotal.subtract(discounts).add(additional).add(taxTotal).setScale(4, RoundingMode.HALF_UP);
        UUID invoiceId = jdbc.queryForObject("""
                INSERT INTO purchase_invoices(shop_id,supplier_id,purchase_order_id,supplier_invoice_number,
                  invoice_date,due_date,subtotal,discount_total,additional_charges,tax_total,total_amount,
                  status,notes,created_by_user_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,'UNPAID',?,?) RETURNING id
                """, UUID.class, shopId, request.supplierId(), request.purchaseOrderId(),
                blankToNull(request.supplierInvoiceNumber()), request.invoiceDate(), request.dueDate(),
                subtotal, discounts, additional, taxTotal, total, blankToNull(request.notes()), actorId);

        List<BigDecimal> chargeAllocations = allocateAdditionalCharges(prepared, additional, allocationBasis);
        for (int i = 0; i < prepared.size(); i++) {
            PreparedInvoiceLine line = prepared.get(i);
            BigDecimal allocated = chargeAllocations.get(i);
            BigDecimal landed = LandedCostCalculator.calculateTotal(
                    line.grossAmount(), line.request().discountAmount(), allocated,
                    line.request().taxAmount(), line.request().taxRecoverable());
            BigDecimal perBase = LandedCostCalculator.perBaseUnit(landed, line.baseQuantity());
            jdbc.update("""
                    INSERT INTO purchase_invoice_items(
                      shop_id,purchase_invoice_id,purchase_order_item_id,sku_id,sku_code_snapshot,sku_name_snapshot,
                      unit_code,conversion_to_base,quantity,base_quantity,unit_price,gross_amount,
                      discount_amount,tax_rate,tax_amount,tax_recoverable,allocated_additional_charge,
                      landed_cost_total,landed_cost_per_base_unit)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, shopId, invoiceId, line.purchaseOrderItemId(), line.sku().id(),
                    line.sku().code(), line.sku().name(),
                    line.sku().unitCode(), line.sku().factor(), line.request().quantity(), line.baseQuantity(),
                    line.request().unitPrice(), line.grossAmount(), line.request().discountAmount(),
                    line.request().taxRate(), line.request().taxAmount(), line.request().taxRecoverable(),
                    allocated, landed, perBase);
        }
        audit.record(shopId, actorId, "PURCHASE_INVOICE_CREATED", "PURCHASE_INVOICE", invoiceId,
                request.supplierInvoiceNumber() == null ? "Supplier invoice recorded" : request.supplierInvoiceNumber());
        return requirePurchaseInvoice(shopId, invoiceId);
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.PurchaseInvoiceView> listPurchaseInvoices(UUID supplierId) {
        UUID shopId = shopScope.requireActiveShopId();
        if (supplierId != null) requireSupplier(shopId, supplierId);
        List<UUID> ids = supplierId == null
                ? jdbc.query("SELECT id FROM purchase_invoices WHERE shop_id=? ORDER BY invoice_date DESC LIMIT 200",
                    (rs,n)->rs.getObject(1,UUID.class), shopId)
                : jdbc.query("SELECT id FROM purchase_invoices WHERE shop_id=? AND supplier_id=? ORDER BY invoice_date DESC LIMIT 200",
                    (rs,n)->rs.getObject(1,UUID.class), shopId, supplierId);
        return ids.stream().map(id -> requirePurchaseInvoice(shopId, id)).toList();
    }

    @Transactional(readOnly = true)
    public ProcurementResponses.PurchaseInvoiceView getPurchaseInvoice(UUID invoiceId) {
        return requirePurchaseInvoice(shopScope.requireActiveShopId(), invoiceId);
    }

    @Transactional
    public ProcurementResponses.SupplierPaymentView recordSupplierPayment(
            UUID actorId, UUID supplierId, ProcurementRequests.SupplierPaymentRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        ProcurementResponses.SupplierView supplier = requireSupplierForUpdate(shopId, supplierId);
        if (!"ACTIVE".equals(supplier.status())) throw new ConflictException("Payments cannot be recorded for an archived supplier.");
        String method = request.paymentMethod().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("CASH","BANK","UPI","CHEQUE","OTHER").contains(method)) {
            throw new IllegalArgumentException("Payment method must be CASH, BANK, UPI, CHEQUE or OTHER.");
        }
        List<ProcurementRequests.SupplierPaymentAllocationRequest> allocations =
                request.allocations() == null ? List.of() : request.allocations();
        Set<UUID> invoiceIds = new HashSet<>();
        BigDecimal allocationTotal = ZERO;
        for (var allocation : allocations) {
            if (!invoiceIds.add(allocation.purchaseInvoiceId())) {
                throw new IllegalArgumentException("A supplier invoice may appear only once in a payment allocation.");
            }
            Map<String,Object> invoice = requireInvoiceRow(shopId, allocation.purchaseInvoiceId(), true);
            if (!supplierId.equals(invoice.get("supplier_id"))) {
                throw new IllegalArgumentException("Payment allocations must belong to the selected supplier.");
            }
            BigDecimal paid = scalar("""
                    SELECT COALESCE(SUM(allocated_amount),0) FROM supplier_payment_allocations
                    WHERE shop_id=? AND purchase_invoice_id=?
                    """, shopId, allocation.purchaseInvoiceId());
            BigDecimal credits = scalar(
                    "SELECT COALESCE(SUM(credit_amount),0) FROM purchase_returns WHERE shop_id=? AND purchase_invoice_id=? AND posting_status='POSTED'",
                    shopId, allocation.purchaseInvoiceId());
            BigDecimal outstanding = ((BigDecimal) invoice.get("total_amount")).subtract(paid).subtract(credits).max(ZERO);
            if (allocation.amount().compareTo(outstanding) > 0) {
                throw new ConflictException("Payment allocation exceeds the invoice's outstanding amount.");
            }
            allocationTotal = allocationTotal.add(allocation.amount());
        }
        if (allocationTotal.compareTo(request.amount()) > 0) {
            throw new IllegalArgumentException("Allocated payments cannot exceed the payment amount.");
        }
        String number = generatedNumber("SP");
        UUID paymentId = jdbc.queryForObject("""
                INSERT INTO supplier_payments(shop_id,supplier_id,payment_number,payment_date,payment_method,
                  amount,reference_number,notes,created_by_user_id)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
                """, UUID.class, shopId, supplierId, number, request.paymentDate(), method,
                request.amount(), blankToNull(request.referenceNumber()), blankToNull(request.notes()), actorId);
        for (var allocation : allocations) {
            jdbc.update("""
                    INSERT INTO supplier_payment_allocations(shop_id,supplier_payment_id,purchase_invoice_id,allocated_amount)
                    VALUES (?,?,?,?)
                    """, shopId, paymentId, allocation.purchaseInvoiceId(), allocation.amount());
            refreshInvoiceStatus(shopId, allocation.purchaseInvoiceId());
        }
        audit.record(shopId, actorId, "SUPPLIER_PAYMENT_RECORDED", "SUPPLIER_PAYMENT", paymentId, number);
        return requireSupplierPayment(shopId, paymentId);
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.SupplierPaymentView> listSupplierPayments(UUID supplierId) {
        UUID shopId = shopScope.requireActiveShopId();
        requireSupplier(shopId, supplierId);
        List<UUID> ids = jdbc.query("""
                SELECT id FROM supplier_payments WHERE shop_id=? AND supplier_id=?
                ORDER BY payment_date DESC,created_at DESC LIMIT 200
                """, (rs,n)->rs.getObject(1,UUID.class), shopId, supplierId);
        return ids.stream().map(id -> requireSupplierPayment(shopId,id)).toList();
    }

    @Transactional(readOnly = true)
    public ProcurementResponses.SupplierBalanceView supplierBalance(UUID supplierId) {
        UUID shopId = shopScope.requireActiveShopId();
        ProcurementResponses.SupplierView supplier = requireSupplier(shopId, supplierId);
        BigDecimal invoiced = scalar("SELECT COALESCE(SUM(total_amount),0) FROM purchase_invoices WHERE shop_id=? AND supplier_id=?",
                shopId, supplierId);
        BigDecimal allocated = scalar("""
                SELECT COALESCE(SUM(a.allocated_amount),0)
                FROM supplier_payment_allocations a
                JOIN supplier_payments p ON p.id=a.supplier_payment_id AND p.shop_id=a.shop_id
                WHERE a.shop_id=? AND p.supplier_id=?
                """, shopId, supplierId);
        BigDecimal advances = scalar("""
                SELECT COALESCE(SUM(p.amount),0)-COALESCE(SUM(a.allocated),0)
                FROM supplier_payments p
                LEFT JOIN (SELECT supplier_payment_id,SUM(allocated_amount) allocated
                           FROM supplier_payment_allocations WHERE shop_id=? GROUP BY supplier_payment_id) a
                  ON a.supplier_payment_id=p.id
                WHERE p.shop_id=? AND p.supplier_id=?
                """, shopId, shopId, supplierId).max(ZERO);
        BigDecimal credits = scalar("SELECT COALESCE(SUM(credit_amount),0) FROM purchase_returns WHERE shop_id=? AND supplier_id=? AND posting_status='POSTED'",
                shopId, supplierId);
        BigDecimal net = invoiced.subtract(allocated).subtract(credits);
        return new ProcurementResponses.SupplierBalanceView(
                supplierId, supplier.name(), invoiced, allocated,
                net.max(ZERO), advances, net.negate().max(ZERO));
    }

    @Transactional
    public ProcurementResponses.PurchaseReturnView recordPurchaseReturn(
            UUID actorId, UUID invoiceId, ProcurementRequests.CreatePurchaseReturnRequest request) {
        UUID shopId = shopScope.requireActiveShopId();
        Map<String,Object> invoice = requireInvoiceRow(shopId, invoiceId, true);
        String reasonCode = request.reasonCode().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("DAMAGED","EXPIRED","WRONG_ITEM","QUALITY_ISSUE","OTHER").contains(reasonCode)) {
            throw new IllegalArgumentException("Return reason must be DAMAGED, EXPIRED, WRONG_ITEM, QUALITY_ISSUE or OTHER.");
        }
        Set<UUID> seen = new HashSet<>();
        List<PreparedReturnLine> prepared = new ArrayList<>();
        BigDecimal totalCredit = ZERO;
        for (var line : request.items()) {
            if (!seen.add(line.purchaseInvoiceItemId())) {
                throw new IllegalArgumentException("An invoice line may appear only once in a purchase return.");
            }
            List<Map<String,Object>> rows = jdbc.query("""
                    SELECT id,unit_code,quantity,base_quantity,conversion_to_base,
                           gross_amount,discount_amount,tax_amount
                    FROM purchase_invoice_items
                    WHERE shop_id=? AND purchase_invoice_id=? AND id=? FOR UPDATE
                    """, (rs,n)->rowMap(rs), shopId, invoiceId, line.purchaseInvoiceItemId());
            if (rows.isEmpty()) throw new ResourceNotFoundException("Purchase invoice line");
            Map<String,Object> item = rows.get(0);
            BigDecimal alreadyReturned = scalar("""
                    SELECT COALESCE(SUM(quantity),0) FROM purchase_return_items
                    WHERE shop_id=? AND purchase_invoice_item_id=?
                    """, shopId, line.purchaseInvoiceItemId());
            BigDecimal originalQuantity = (BigDecimal)item.get("quantity");
            if (line.quantity().compareTo(originalQuantity.subtract(alreadyReturned)) > 0) {
                throw new ConflictException("Purchase return quantity exceeds the unreturned invoice quantity.");
            }
            BigDecimal ratio = line.quantity().divide(originalQuantity, 12, RoundingMode.HALF_UP);
            BigDecimal gross = ((BigDecimal)item.get("gross_amount")).multiply(ratio);
            BigDecimal discount = ((BigDecimal)item.get("discount_amount")).multiply(ratio);
            BigDecimal tax = ((BigDecimal)item.get("tax_amount")).multiply(ratio);
            BigDecimal credit = gross.subtract(discount).add(tax).setScale(4, RoundingMode.HALF_UP);
            if (credit.signum() <= 0) throw new IllegalArgumentException("A purchase return line must produce a positive supplier credit.");
            BigDecimal factor = (BigDecimal)item.get("conversion_to_base");
            BigDecimal baseQty = line.quantity().multiply(factor).setScale(6, RoundingMode.HALF_UP);
            prepared.add(new PreparedReturnLine(line.purchaseInvoiceItemId(),line.quantity(),
                    (String)item.get("unit_code"),baseQty,credit));
            totalCredit=totalCredit.add(credit);
        }
        UUID supplierId=(UUID)invoice.get("supplier_id");
        String returnNumber=generatedNumber("PR");
        UUID returnId=jdbc.queryForObject("""
                INSERT INTO purchase_returns(shop_id,supplier_id,purchase_invoice_id,return_number,
                  return_date,reason_code,reason,credit_amount,created_by_user_id)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
                """,UUID.class,shopId,supplierId,invoiceId,returnNumber,request.returnDate(),
                reasonCode,blankToNull(request.reason()),totalCredit,actorId);
        for(PreparedReturnLine line:prepared){
            jdbc.update("""
                    INSERT INTO purchase_return_items(shop_id,purchase_return_id,purchase_invoice_item_id,
                      quantity,unit_code,base_quantity,credit_amount)
                    VALUES (?,?,?,?,?,?,?)
                    """,shopId,returnId,line.invoiceItemId(),line.quantity(),line.unitCode(),
                    line.baseQuantity(),line.creditAmount());
        }
        refreshInvoiceStatus(shopId,invoiceId);
        audit.record(shopId,actorId,"PURCHASE_RETURN_RECORDED","PURCHASE_RETURN",returnId,returnNumber);
        return requirePurchaseReturn(shopId,returnId);
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.PurchaseReturnView> listPurchaseReturns(UUID invoiceId) {
        UUID shopId=shopScope.requireActiveShopId();
        requireInvoiceRow(shopId,invoiceId,false);
        List<UUID> ids=jdbc.query("""
                SELECT id FROM purchase_returns WHERE shop_id=? AND purchase_invoice_id=?
                ORDER BY return_date DESC,created_at DESC
                """,(rs,n)->rs.getObject(1,UUID.class),shopId,invoiceId);
        return ids.stream().map(id->requirePurchaseReturn(shopId,id)).toList();
    }

    private ProcurementResponses.PurchaseReturnView requirePurchaseReturn(UUID shopId,UUID id) {
        List<Map<String,Object>> rows=jdbc.query("SELECT * FROM purchase_returns WHERE shop_id=? AND id=?",
                (rs,n)->rowMap(rs),shopId,id);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Purchase return");
        Map<String,Object> r=rows.get(0);
        List<ProcurementResponses.PurchaseReturnItemView> items=jdbc.query("""
                SELECT * FROM purchase_return_items WHERE shop_id=? AND purchase_return_id=? ORDER BY created_at
                """,(rs,n)->new ProcurementResponses.PurchaseReturnItemView(
                rs.getObject("id",UUID.class),rs.getObject("purchase_invoice_item_id",UUID.class),
                rs.getBigDecimal("quantity"),rs.getString("unit_code"),
                rs.getBigDecimal("base_quantity"),rs.getBigDecimal("credit_amount")),shopId,id);
        return new ProcurementResponses.PurchaseReturnView(
                (UUID)r.get("id"),(String)r.get("return_number"),(UUID)r.get("supplier_id"),
                (UUID)r.get("purchase_invoice_id"),asLocalDate(r.get("return_date")),
                (String)r.get("reason_code"),(String)r.get("reason"),
                (BigDecimal)r.get("credit_amount"),(String)r.get("posting_status"),
                ((Number)r.get("posting_attempts")).intValue(),(String)r.get("posting_failure_reason"),
                r.get("posted_at")==null?null:asInstant(r.get("posted_at")),items);
    }

    @Transactional(readOnly = true)
    public List<ProcurementResponses.SupplierPriceComparisonView> compareSupplierPrices(UUID skuId) {
        UUID shopId = shopScope.requireActiveShopId();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM skus WHERE shop_id=? AND id=?",
                Integer.class, shopId, skuId);
        if (exists == null || exists == 0) throw new ResourceNotFoundException("SKU");
        return jdbc.query("""
                SELECT s.id supplier_id,s.name supplier_name,pii.sku_id,
                       pii.sku_code_snapshot sku_code,pii.sku_name_snapshot sku_name,
                       sku.base_unit_code unit_code,pii.landed_cost_per_base_unit,
                       pi.invoice_date,pi.supplier_invoice_number
                FROM purchase_invoice_items pii
                JOIN purchase_invoices pi ON pi.id=pii.purchase_invoice_id AND pi.shop_id=pii.shop_id
                JOIN suppliers s ON s.id=pi.supplier_id AND s.shop_id=pi.shop_id
                JOIN skus sku ON sku.id=pii.sku_id AND sku.shop_id=pii.shop_id
                WHERE pii.shop_id=? AND pii.sku_id=?
                ORDER BY pii.landed_cost_per_base_unit ASC,pi.invoice_date DESC
                LIMIT 100
                """, (rs,n)->new ProcurementResponses.SupplierPriceComparisonView(
                rs.getObject("supplier_id",UUID.class),rs.getString("supplier_name"),
                rs.getObject("sku_id",UUID.class),rs.getString("sku_code"),rs.getString("sku_name"),
                rs.getString("unit_code"),rs.getBigDecimal("landed_cost_per_base_unit"),
                rs.getObject("invoice_date",LocalDate.class),rs.getString("supplier_invoice_number")),
                shopId, skuId);
    }

    private ProcurementResponses.SupplierView requireSupplier(UUID shopId, UUID id) {
        List<ProcurementResponses.SupplierView> rows = jdbc.query(
                "SELECT * FROM suppliers WHERE shop_id=? AND id=?",
                this::supplierRow, shopId, id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Supplier");
        return rows.get(0);
    }

    private ProcurementResponses.SupplierView requireSupplierForUpdate(UUID shopId, UUID id) {
        List<ProcurementResponses.SupplierView> rows = jdbc.query(
                "SELECT * FROM suppliers WHERE shop_id=? AND id=? FOR UPDATE",
                this::supplierRow, shopId, id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Supplier");
        return rows.get(0);
    }

    private ProcurementResponses.SupplierView supplierRow(ResultSet rs, int row) throws SQLException {
        return new ProcurementResponses.SupplierView(
                rs.getObject("id",UUID.class),rs.getString("name"),rs.getString("contact_person"),
                rs.getString("phone"),rs.getString("email"),rs.getString("address"),rs.getString("gstin"),
                rs.getString("notes"),rs.getString("status"),rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private ProcurementResponses.PurchaseOrderView requirePurchaseOrder(UUID shopId, UUID id) {
        List<Map<String,Object>> rows = jdbc.query("""
                SELECT po.*,s.name supplier_name FROM purchase_orders po
                JOIN suppliers s ON s.id=po.supplier_id AND s.shop_id=po.shop_id
                WHERE po.shop_id=? AND po.id=?
                """, (rs,n)->rowMap(rs), shopId,id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Purchase order");
        Map<String,Object> r=rows.get(0);
        List<ProcurementResponses.PurchaseOrderItemView> items=jdbc.query("""
                SELECT * FROM purchase_order_items WHERE shop_id=? AND purchase_order_id=? ORDER BY created_at
                """,(rs,n)->{
                    BigDecimal ordered=rs.getBigDecimal("ordered_quantity");
                    BigDecimal accepted=rs.getBigDecimal("accepted_quantity");
                    return new ProcurementResponses.PurchaseOrderItemView(
                            rs.getObject("id",UUID.class),rs.getObject("sku_id",UUID.class),
                            rs.getString("sku_code_snapshot"),rs.getString("sku_name_snapshot"),
                            rs.getString("unit_code"),rs.getBigDecimal("conversion_to_base"),
                            ordered,accepted,rs.getBigDecimal("rejected_quantity"),
                            ordered.subtract(accepted),rs.getBigDecimal("quoted_unit_price"));
                },shopId,id);
        return new ProcurementResponses.PurchaseOrderView(
                (UUID)r.get("id"),(String)r.get("order_number"),(UUID)r.get("supplier_id"),
                (String)r.get("supplier_name"),(String)r.get("status"),
                r.get("ordered_at")==null?null:asInstant(r.get("ordered_at")),
                asLocalDate(r.get("expected_date")),(String)r.get("notes"),items);
    }

    private ProcurementResponses.GoodsReceiptView requireGoodsReceipt(UUID shopId, UUID id) {
        List<Map<String,Object>> rows=jdbc.query("SELECT * FROM goods_receipts WHERE shop_id=? AND id=?",
                (rs,n)->rowMap(rs),shopId,id);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Goods receipt");
        Map<String,Object> r=rows.get(0);
        List<ProcurementResponses.GoodsReceiptItemView> items=jdbc.query("""
                SELECT * FROM goods_receipt_items WHERE shop_id=? AND goods_receipt_id=? ORDER BY created_at
                """,(rs,n)->new ProcurementResponses.GoodsReceiptItemView(
                rs.getObject("id",UUID.class),rs.getObject("purchase_order_item_id",UUID.class),
                rs.getBigDecimal("accepted_quantity"),rs.getBigDecimal("rejected_quantity"),
                rs.getString("rejection_reason")),shopId,id);
        return new ProcurementResponses.GoodsReceiptView((UUID)r.get("id"),(String)r.get("receipt_number"),
                (UUID)r.get("purchase_order_id"),asInstant(r.get("received_at")),
                (String)r.get("notes"),(String)r.get("posting_status"),
                ((Number)r.get("posting_attempts")).intValue(),(String)r.get("posting_failure_reason"),
                r.get("posted_at")==null?null:asInstant(r.get("posted_at")),items);
    }

    private ProcurementResponses.PurchaseInvoiceView requirePurchaseInvoice(UUID shopId, UUID id) {
        Map<String,Object> r=requireInvoiceRow(shopId,id,false);
        BigDecimal paid=scalar("SELECT COALESCE(SUM(allocated_amount),0) FROM supplier_payment_allocations WHERE shop_id=? AND purchase_invoice_id=?",shopId,id);
        List<ProcurementResponses.PurchaseInvoiceItemView> items=jdbc.query("""
                SELECT * FROM purchase_invoice_items WHERE shop_id=? AND purchase_invoice_id=? ORDER BY created_at
                """,(rs,n)->new ProcurementResponses.PurchaseInvoiceItemView(
                rs.getObject("id",UUID.class),rs.getObject("sku_id",UUID.class),
                rs.getObject("purchase_order_item_id",UUID.class),
                rs.getString("sku_code_snapshot"),rs.getString("sku_name_snapshot"),rs.getString("unit_code"),
                rs.getBigDecimal("quantity"),rs.getBigDecimal("base_quantity"),rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("gross_amount"),rs.getBigDecimal("discount_amount"),rs.getBigDecimal("tax_rate"),rs.getBigDecimal("tax_amount"),
                rs.getBoolean("tax_recoverable"),rs.getBigDecimal("allocated_additional_charge"),
                rs.getBigDecimal("landed_cost_total"),rs.getBigDecimal("landed_cost_per_base_unit")),shopId,id);
        BigDecimal total=(BigDecimal)r.get("total_amount");
        BigDecimal credits=scalar("SELECT COALESCE(SUM(credit_amount),0) FROM purchase_returns WHERE shop_id=? AND purchase_invoice_id=? AND posting_status='POSTED'",shopId,id);
        return new ProcurementResponses.PurchaseInvoiceView(
                (UUID)r.get("id"),(UUID)r.get("supplier_id"),(String)r.get("supplier_name"),
                (UUID)r.get("purchase_order_id"),(String)r.get("supplier_invoice_number"),
                asLocalDate(r.get("invoice_date")),asLocalDate(r.get("due_date")),
                (BigDecimal)r.get("subtotal"),(BigDecimal)r.get("discount_total"),
                (BigDecimal)r.get("additional_charges"),(BigDecimal)r.get("tax_total"),
                total,paid,total.subtract(paid).subtract(credits).max(ZERO),(String)r.get("status"),items);
    }

    private Map<String,Object> requireInvoiceRow(UUID shopId,UUID id,boolean lock) {
        String sql="""
                SELECT pi.*,s.name supplier_name FROM purchase_invoices pi
                JOIN suppliers s ON s.id=pi.supplier_id AND s.shop_id=pi.shop_id
                WHERE pi.shop_id=? AND pi.id=?
                """+(lock?" FOR UPDATE OF pi":"");
        List<Map<String,Object>> rows=jdbc.query(sql,(rs,n)->rowMap(rs),shopId,id);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Purchase invoice");
        return rows.get(0);
    }

    private ProcurementResponses.SupplierPaymentView requireSupplierPayment(UUID shopId,UUID id) {
        List<Map<String,Object>> rows=jdbc.query("""
                SELECT p.*,COALESCE(SUM(a.allocated_amount),0) allocated
                FROM supplier_payments p LEFT JOIN supplier_payment_allocations a
                  ON a.supplier_payment_id=p.id AND a.shop_id=p.shop_id
                WHERE p.shop_id=? AND p.id=?
                GROUP BY p.id
                """,(rs,n)->rowMap(rs),shopId,id);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Supplier payment");
        Map<String,Object> r=rows.get(0);
        BigDecimal amount=(BigDecimal)r.get("amount"),allocated=(BigDecimal)r.get("allocated");
        return new ProcurementResponses.SupplierPaymentView(
                (UUID)r.get("id"),(String)r.get("payment_number"),(UUID)r.get("supplier_id"),
                asLocalDate(r.get("payment_date")),(String)r.get("payment_method"),amount,allocated,
                amount.subtract(allocated),(String)r.get("reference_number"));
    }

    private Map<String,Object> requireOrderRow(UUID shopId,UUID orderId,boolean lock) {
        String sql="SELECT * FROM purchase_orders WHERE shop_id=? AND id=?"+(lock?" FOR UPDATE":"");
        List<Map<String,Object>> rows=jdbc.query(sql,(rs,n)->rowMap(rs),shopId,orderId);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Purchase order");
        return rows.get(0);
    }

    private SkuSnapshot requireSkuAndConversion(UUID shopId,UUID skuId,String unitCode) {
        List<SkuSnapshot> rows=jdbc.query("""
                SELECT s.id,s.sku_code,s.display_name,c.unit_code,c.to_base_factor
                FROM skus s JOIN sku_unit_conversions c
                  ON c.sku_id=s.id AND c.shop_id=s.shop_id
                WHERE s.shop_id=? AND s.id=? AND s.status='ACTIVE'
                  AND c.unit_code=upper(?) AND c.active=true
                """,(rs,n)->new SkuSnapshot(rs.getObject("id",UUID.class),rs.getString("sku_code"),
                rs.getString("display_name"),rs.getString("unit_code"),rs.getBigDecimal("to_base_factor")),
                shopId,skuId,unitCode);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Active SKU or unit conversion");
        return rows.get(0);
    }

    private void refreshInvoiceStatus(UUID shopId,UUID invoiceId) {
        jdbc.update("""
                UPDATE purchase_invoices pi SET status=CASE
                  WHEN COALESCE((SELECT SUM(allocated_amount) FROM supplier_payment_allocations a
                                 WHERE a.shop_id=pi.shop_id AND a.purchase_invoice_id=pi.id),0)
                     + COALESCE((SELECT SUM(pr.credit_amount) FROM purchase_returns pr
                                 WHERE pr.shop_id=pi.shop_id AND pr.purchase_invoice_id=pi.id AND pr.posting_status='POSTED'),0)=0 THEN 'UNPAID'
                  WHEN COALESCE((SELECT SUM(allocated_amount) FROM supplier_payment_allocations a
                                 WHERE a.shop_id=pi.shop_id AND a.purchase_invoice_id=pi.id),0)
                     + COALESCE((SELECT SUM(pr.credit_amount) FROM purchase_returns pr
                                 WHERE pr.shop_id=pi.shop_id AND pr.purchase_invoice_id=pi.id AND pr.posting_status='POSTED'),0)>=pi.total_amount THEN 'PAID'
                  ELSE 'PARTIALLY_PAID' END,
                  updated_at=now()
                WHERE pi.shop_id=? AND pi.id=?
                """,shopId,invoiceId);
    }

    private List<BigDecimal> allocateAdditionalCharges(
            List<PreparedInvoiceLine> lines, BigDecimal additional, BigDecimal allocationBasis) {
        List<BigDecimal> allocations = new ArrayList<>(Collections.nCopies(lines.size(), ZERO));
        if (additional.signum() == 0) return allocations;
        if (allocationBasis.signum() == 0) {
            BigDecimal allocated = ZERO;
            for (int i = 0; i < lines.size(); i++) {
                BigDecimal amount = i == lines.size() - 1
                        ? additional.subtract(allocated)
                        : additional.divide(BigDecimal.valueOf(lines.size()), 4, RoundingMode.HALF_UP);
                allocations.set(i, amount);
                allocated = allocated.add(amount);
            }
            return allocations;
        }
        BigDecimal allocated = ZERO;
        int lastPositiveIndex = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).netAmount().signum() > 0) lastPositiveIndex = i;
        }
        for (int i = 0; i < lines.size(); i++) {
            BigDecimal weight = lines.get(i).netAmount();
            if (weight.signum() == 0) continue;
            BigDecimal amount = i == lastPositiveIndex
                    ? additional.subtract(allocated)
                    : additional.multiply(weight).divide(allocationBasis, 4, RoundingMode.HALF_UP);
            amount = amount.max(ZERO).min(additional.subtract(allocated).max(ZERO));
            allocations.set(i, amount);
            allocated = allocated.add(amount);
        }
        return allocations;
    }

    private BigDecimal scalar(String sql,Object... args) {
        BigDecimal value=jdbc.queryForObject(sql,BigDecimal.class,args);
        return value==null?ZERO:value;
    }

    private String generatedNumber(String prefix) {
        return prefix+"-"+UUID.randomUUID().toString().substring(0,12).toUpperCase(Locale.ROOT);
    }

    private static String normalizePhone(String value) {
        String normalized = blankToNull(value);
        if (normalized == null) return null;
        return normalized.replaceAll("[\\s()\\-]", "");
    }

    private static String blankToNull(String value) {
        return value==null||value.isBlank()?null:value.trim();
    }

    private static LocalDate asLocalDate(Object value) {
        if (value == null) return null;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof LocalDate localDate) return localDate;
        throw new IllegalStateException("Unsupported database date representation.");
    }

    private static Instant asInstant(Object value) {
        if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
        if (value instanceof OffsetDateTime offsetDateTime) return offsetDateTime.toInstant();
        if (value instanceof Instant instant) return instant;
        throw new IllegalStateException("Unsupported database timestamp representation.");
    }

    private static Map<String,Object> rowMap(ResultSet rs) throws SQLException {
        Map<String,Object> result=new HashMap<>();
        var metadata=rs.getMetaData();
        for(int i=1;i<=metadata.getColumnCount();i++) result.put(metadata.getColumnLabel(i),rs.getObject(i));
        return result;
    }

    private record SkuSnapshot(UUID id,String code,String name,String unitCode,BigDecimal factor) {}
    private record PreparedReturnLine(UUID invoiceItemId,BigDecimal quantity,String unitCode,BigDecimal baseQuantity,BigDecimal creditAmount) {}
    private record PreparedInvoiceLine(
            SkuSnapshot sku, UUID purchaseOrderItemId,
            ProcurementRequests.PurchaseInvoiceItemRequest request,
            BigDecimal grossAmount,BigDecimal netAmount,BigDecimal baseQuantity) {}
}
