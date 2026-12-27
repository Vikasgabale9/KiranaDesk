package com.kirana.sales.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ConflictException;
import com.kirana.common.exception.ResourceNotFoundException;
import com.kirana.common.security.ShopScopeGuard;
import com.kirana.sales.api.SalesRequests;
import com.kirana.sales.api.SalesResponses;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Instant;
import java.util.*;

@Service
public class SalesService {
    private static final BigDecimal ZERO4=new BigDecimal("0.0000");
    private static final BigDecimal ZERO6=new BigDecimal("0.000000");
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard scope;
    private final AuditService audit;

    public SalesService(JdbcTemplate jdbc,ShopScopeGuard scope,AuditService audit) {
        this.jdbc=jdbc; this.scope=scope; this.audit=audit;
    }

    @Transactional
    public SalesResponses.Invoice create(UUID actor,SalesRequests.CreateSaleRequest r) {
        UUID shop=scope.requireActiveShopId();
        // Serialize invoice creation per shop so idempotency and numbering remain race-safe.
        jdbc.queryForList("SELECT id FROM shops WHERE id=? FOR UPDATE",shop);
        String fingerprint=fingerprint(r.toString());
        List<Map<String,Object>> prior=jdbc.queryForList(
            "SELECT id,request_fingerprint FROM sales_invoices WHERE shop_id=? AND idempotency_key=?",shop,r.idempotencyKey());
        if(!prior.isEmpty()) {
            if(!fingerprint.equals(prior.get(0).get("request_fingerprint")))
                throw new ConflictException("This idempotency key was already used for a different sale request.");
            return invoice(shop,(UUID)prior.get(0).get("id"));
        }

        Set<UUID> skuIds=new TreeSet<>((a,b)->a.toString().compareTo(b.toString()));
        for(var line:r.items()) if(!skuIds.add(line.skuId()))
            throw new IllegalArgumentException("A SKU may appear only once on an invoice.");
        for(UUID sku:skuIds) {
            if(jdbc.queryForList("SELECT id FROM skus WHERE shop_id=? AND id=? AND status='ACTIVE' FOR UPDATE",shop,sku).isEmpty())
                throw new ResourceNotFoundException("An active SKU was not found in this shop.");
        }

        List<PreparedLine> prepared=new ArrayList<>();
        BigDecimal subtotal=ZERO4,discountTotal=ZERO4,taxTotal=ZERO4,total=ZERO4;
        for(var item:r.items()) {
            PreparedLine p=prepareLine(shop,item);
            prepared.add(p);
            subtotal=subtotal.add(p.gross());
            discountTotal=discountTotal.add(p.discount());
            taxTotal=taxTotal.add(p.tax());
            total=total.add(p.lineTotal());
        }
        subtotal=money(subtotal); discountTotal=money(discountTotal); taxTotal=money(taxTotal); total=money(total);
        BigDecimal paid=money(r.paidAmount());
        if(paid.compareTo(total)>0) throw new IllegalArgumentException("Payment cannot exceed the invoice total.");
        BigDecimal due=money(total.subtract(paid));
        UUID customerId=r.customerId();
        if(due.signum()>0 && customerId==null)
            throw new ConflictException("A customer must be selected when the sale has an unpaid balance.");
        if(customerId!=null) {
            lockCustomer(shop,customerId);
            Map<String,Object> customer=one("SELECT status,credit_limit FROM customers WHERE shop_id=? AND id=?",shop,customerId);
            if(!"ACTIVE".equals(customer.get("status"))) throw new ConflictException("Archived customers cannot be billed.");
            BigDecimal limit=(BigDecimal)customer.get("credit_limit");
            if(due.signum()>0 && limit!=null) {
                BigDecimal outstanding=scalar("SELECT COALESCE(SUM(debit_amount-credit_amount),0) FROM customer_ledger_entries WHERE shop_id=? AND customer_id=?",shop,customerId);
                if(outstanding.add(due).compareTo(limit)>0)
                    throw new ConflictException("The unpaid amount exceeds the customer's remaining credit limit.");
            }
        }
        String fy=financialYear(shop,r.invoiceDate());
        long sequence=nextInvoiceNumber(shop,fy);
        String invoiceNumber="INV-"+fy.replace("-","")+"-"+String.format(Locale.ROOT,"%06d",sequence);
        String status=due.signum()==0?"PAID":paid.signum()==0?"CREDIT":"PARTIALLY_PAID";
        UUID invoiceId=jdbc.queryForObject("""
            INSERT INTO sales_invoices(shop_id,invoice_number,financial_year,customer_id,invoice_date,
              subtotal,discount_total,tax_total,total_amount,paid_amount,due_amount,status,idempotency_key,request_fingerprint,notes,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
            """,UUID.class,shop,invoiceNumber,fy,customerId,r.invoiceDate(),subtotal,discountTotal,taxTotal,
            total,paid,due,status,r.idempotencyKey(),fingerprint,blank(r.notes()),actor);

        for(PreparedLine p:prepared) {
            UUID lineId=jdbc.queryForObject("""
                INSERT INTO sales_invoice_items(shop_id,sales_invoice_id,sku_id,sku_code_snapshot,sku_name_snapshot,
                  unit_code,conversion_to_base,quantity,base_quantity,unit_price,gross_amount,discount_amount,
                  tax_rate,tax_amount,line_total,cogs_total,cogs_per_base_unit)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
                """,UUID.class,shop,invoiceId,p.skuId(),p.skuCode(),p.skuName(),p.unitCode(),p.factor(),
                p.quantity(),p.baseQuantity(),p.unitPrice(),p.gross(),p.discount(),p.taxRate(),p.tax(),
                p.lineTotal(),ZERO4,ZERO6);
            CostResult cogs=consumeForSale(shop,actor,p.skuId(),lineId,p.baseQuantity(),invoiceId);
            jdbc.update("UPDATE sales_invoice_items SET cogs_total=?,cogs_per_base_unit=? WHERE shop_id=? AND id=?",
                cogs.total(),cogs.unitCost(),shop,lineId);
            refreshBalance(shop,p.skuId());
        }

        if(paid.signum()>0) {
            String method=r.paymentMethod().trim().toUpperCase(Locale.ROOT);
            if(!List.of("CASH","BANK","UPI","CARD","OTHER").contains(method))
                throw new IllegalArgumentException("Unsupported payment method.");
            String paymentNo="SP-"+UUID.randomUUID().toString().substring(0,12).toUpperCase(Locale.ROOT);
            jdbc.update("""
                INSERT INTO sales_payments(shop_id,sales_invoice_id,payment_number,payment_date,payment_method,
                  amount,reference_number,created_by_user_id)
                VALUES (?,?,?,?,?,?,?,?)
                """,shop,invoiceId,paymentNo,r.invoiceDate(),method,paid,blank(r.paymentReference()),actor);
        }
        if(due.signum()>0) {
            String chargeNo="SALE-"+UUID.randomUUID().toString().substring(0,12).toUpperCase(Locale.ROOT);
            UUID chargeId=jdbc.queryForObject("""
                INSERT INTO customer_charges(shop_id,customer_id,charge_number,charge_date,description,
                  reference_type,reference_id,amount,created_by_user_id)
                VALUES (?,?,?,?,?,'SALE',?,?,?) RETURNING id
                """,UUID.class,shop,customerId,chargeNo,r.invoiceDate(),"Unpaid balance for "+invoiceNumber,invoiceId,due,actor);
            jdbc.update("""
                INSERT INTO customer_ledger_entries(shop_id,customer_id,entry_type,debit_amount,credit_amount,
                  reference_type,reference_id,description,created_by_user_id)
                VALUES (?,?, 'CHARGE', ?,0,'SALE',?,?,?)
                """,shop,customerId,due,invoiceId,"Unpaid balance for "+invoiceNumber,actor);
        }
        audit.record(shop,actor,"SALES_INVOICE_CREATED","SALES_INVOICE",invoiceId,invoiceNumber);
        return invoice(shop,invoiceId);
    }

    @Transactional
    public SalesResponses.SalesReturn createReturn(UUID actor,UUID invoiceId,SalesRequests.CreateReturnRequest r) {
        UUID shop=scope.requireActiveShopId();
        Map<String,Object> invoice=one("SELECT id,customer_id,invoice_number FROM sales_invoices WHERE shop_id=? AND id=? FOR UPDATE",shop,invoiceId);
        UUID customer=(UUID)invoice.get("customer_id");
        if(customer==null) throw new ConflictException("A customer-linked invoice is required for store-credit returns.");
        lockCustomer(shop,customer);
        Set<UUID> ids=new HashSet<>();
        BigDecimal creditTotal=ZERO4;
        List<PreparedReturn> prepared=new ArrayList<>();
        for(var item:r.items()) {
            if(!ids.add(item.salesInvoiceItemId())) throw new IllegalArgumentException("A sales invoice line may appear only once in a return.");
            if(item.acceptedQuantity().add(item.rejectedQuantity()).compareTo(item.quantity())!=0)
                throw new IllegalArgumentException("Accepted and rejected quantities must equal the returned quantity.");
            Map<String,Object> line=one("""
                SELECT id,sku_id,quantity,base_quantity,conversion_to_base,line_total,cogs_per_base_unit
                FROM sales_invoice_items WHERE shop_id=? AND sales_invoice_id=? AND id=? FOR UPDATE
                """,shop,invoiceId,item.salesInvoiceItemId());
            BigDecimal previouslyReturned=scalar("""
                SELECT COALESCE(SUM(sri.quantity),0) FROM sales_return_items sri
                JOIN sales_returns sr ON sr.shop_id=sri.shop_id AND sr.id=sri.sales_return_id
                WHERE sri.shop_id=? AND sr.sales_invoice_id=? AND sri.sales_invoice_item_id=?
                """,shop,invoiceId,item.salesInvoiceItemId());
            BigDecimal sold=(BigDecimal)line.get("quantity");
            if(previouslyReturned.add(item.quantity()).compareTo(sold)>0)
                throw new ConflictException("Return quantity exceeds the quantity originally sold.");
            BigDecimal lineTotal=(BigDecimal)line.get("line_total");
            if(item.acceptedQuantity().signum()<=0)
                throw new IllegalArgumentException("At least one returned unit must pass inspection before a credit is issued.");
            BigDecimal credit=money(lineTotal.multiply(item.acceptedQuantity()).divide(sold,8,RoundingMode.HALF_UP));
            if(credit.signum()<=0) throw new IllegalArgumentException("Return credit must be greater than zero.");
            BigDecimal factor=(BigDecimal)line.get("conversion_to_base");
            BigDecimal acceptedBase=item.acceptedQuantity().multiply(factor).setScale(6,RoundingMode.HALF_UP);
            BigDecimal rejectedBase=item.rejectedQuantity().multiply(factor).setScale(6,RoundingMode.HALF_UP);
            prepared.add(new PreparedReturn(item.salesInvoiceItemId(),(UUID)line.get("sku_id"),item.quantity(),
                item.acceptedQuantity(),item.rejectedQuantity(),acceptedBase,rejectedBase,credit,
                (BigDecimal)line.get("cogs_per_base_unit")));
            creditTotal=creditTotal.add(credit);
        }
        creditTotal=money(creditTotal);
        String returnNo="SR-"+UUID.randomUUID().toString().substring(0,12).toUpperCase(Locale.ROOT);
        UUID returnId=jdbc.queryForObject("""
            INSERT INTO sales_returns(shop_id,sales_invoice_id,return_number,return_date,reason_code,reason,credit_amount,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?) RETURNING id
            """,UUID.class,shop,invoiceId,returnNo,r.returnDate(),r.reasonCode().trim().toUpperCase(Locale.ROOT),
            blank(r.reason()),creditTotal,actor);
        for(PreparedReturn p:prepared) {
            UUID returnItem=jdbc.queryForObject("""
                INSERT INTO sales_return_items(shop_id,sales_return_id,sales_invoice_item_id,quantity,
                  accepted_quantity,rejected_quantity,credit_amount)
                VALUES (?,?,?,?,?,?,?) RETURNING id
                """,UUID.class,shop,returnId,p.invoiceItemId(),p.quantity(),p.accepted(),p.rejected(),p.credit());
            if(p.acceptedBase().signum()>0) {
                BigDecimal remaining=p.acceptedBase();
                List<Map<String,Object>> originalBatches=jdbc.queryForList("""
                    SELECT a.batch_id,a.quantity,b.expiry_date,b.received_date,
                      COALESCE((SELECT SUM(x.quantity) FROM sales_return_batch_allocations x
                                JOIN sales_return_items sri ON sri.shop_id=x.shop_id AND sri.id=x.sales_return_item_id
                                WHERE x.shop_id=a.shop_id AND x.source_sale_batch_id=a.batch_id
                                  AND sri.sales_invoice_item_id=?),0) returned_quantity
                    FROM sale_line_batch_allocations a
                    JOIN inventory_batches b ON b.shop_id=a.shop_id AND b.id=a.batch_id
                    WHERE a.shop_id=? AND a.sales_invoice_item_id=?
                    ORDER BY b.expiry_date NULLS LAST,b.received_date,a.created_at,a.id
                    FOR UPDATE OF b
                    """,p.invoiceItemId(),shop,p.invoiceItemId());
                for(var source:originalBatches) {
                    if(remaining.signum()==0) break;
                    BigDecimal availableFromSource=((BigDecimal)source.get("quantity"))
                        .subtract((BigDecimal)source.get("returned_quantity"));
                    if(availableFromSource.signum()<=0) continue;
                    BigDecimal take=remaining.min(availableFromSource);
                    UUID restockBatch=jdbc.queryForObject("""
                        INSERT INTO inventory_batches(shop_id,sku_id,batch_number,expiry_date,received_date,
                          initial_quantity,remaining_quantity,source_type,source_id)
                        VALUES (?,?,?,?,?,?,?,'RETURN_ACCEPTED',?) RETURNING id
                        """,UUID.class,shop,p.skuId(),"RET-"+returnNo+"-"+UUID.randomUUID().toString().substring(0,6),
                        source.get("expiry_date"),r.returnDate(),take,take,returnId);
                    jdbc.update("""
                        INSERT INTO sales_return_batch_allocations(shop_id,sales_return_item_id,source_sale_batch_id,
                          restock_batch_id,quantity) VALUES (?,?,?,?,?)
                        """,shop,returnItem,source.get("batch_id"),restockBatch,take);
                    remaining=remaining.subtract(take);
                }
                if(remaining.signum()>0)
                    throw new ConflictException("Accepted return quantity exceeds the quantity originally allocated from physical batches.");
                jdbc.update("""
                    INSERT INTO inventory_cost_layers(shop_id,sku_id,source_type,source_id,original_quantity,
                      remaining_quantity,unit_cost) VALUES (?,?, 'RETURN_RESTOCK',?,?,?,?)
                    """,shop,p.skuId(),returnId,p.acceptedBase(),p.acceptedBase(),p.cogsPerBase());
                jdbc.update("""
                    INSERT INTO stock_movements(shop_id,sku_id,batch_id,movement_type,direction,quantity,unit_cost,
                      total_cost,reference_type,reference_id,reason,created_by_user_id)
                    VALUES (?,?,NULL,'SALE_RETURN','IN',?,?,?,'SALES_RETURN',?,'Accepted customer return',?)
                    """,shop,p.skuId(),p.acceptedBase(),p.cogsPerBase(),
                    money(p.acceptedBase().multiply(p.cogsPerBase())),"SALES_RETURN",returnId,actor);
                refreshBalance(shop,p.skuId());
            }
        }
        List<Map<String,Object>> chargeRows=jdbc.queryForList("""
            SELECT id,amount FROM customer_charges WHERE shop_id=? AND customer_id=?
              AND reference_type='SALE' AND reference_id=? FOR UPDATE
            """,shop,customer,invoiceId);
        if(!chargeRows.isEmpty()) {
            UUID chargeId=(UUID)chargeRows.get(0).get("id");
            BigDecimal paidOnCharge=scalar("""
                SELECT COALESCE(SUM(allocated_amount),0) FROM customer_payment_allocations
                WHERE shop_id=? AND customer_charge_id=?
                """,shop,chargeId);
            BigDecimal creditedOnCharge=scalar("""
                SELECT COALESCE(SUM(amount),0) FROM customer_charge_credits
                WHERE shop_id=? AND customer_charge_id=?
                """,shop,chargeId);
            BigDecimal chargeOutstanding=((BigDecimal)chargeRows.get(0).get("amount"))
                .subtract(paidOnCharge).subtract(creditedOnCharge).max(ZERO4);
            BigDecimal creditToCharge=creditTotal.min(chargeOutstanding);
            if(creditToCharge.signum()>0) jdbc.update("""
                INSERT INTO customer_charge_credits(shop_id,customer_charge_id,sales_return_id,amount)
                VALUES (?,?,?,?)
                """,shop,chargeId,returnId,creditToCharge);
        }
        jdbc.update("""
            INSERT INTO customer_ledger_entries(shop_id,customer_id,entry_type,debit_amount,credit_amount,
              reference_type,reference_id,description,created_by_user_id)
            VALUES (?,?, 'ADJUSTMENT_CREDIT',0,?,'SALES_RETURN',?,?,?)
            """,shop,customer,creditTotal,returnId,"Store credit for return "+returnNo,actor);
        jdbc.update("""
            INSERT INTO sales_return_restock_postings(shop_id,sales_return_id,posted_by_user_id)
            VALUES (?,?,?)
            """,shop,returnId,actor);
        audit.record(shop,actor,"SALES_RETURN_RECORDED","SALES_RETURN",returnId,returnNo);
        return salesReturn(shop,returnId);
    }

    @Transactional(readOnly=true)
    public SalesResponses.Invoice getInvoice(UUID id) {
        UUID shop=scope.requireActiveShopId();
        if(!exists("SELECT EXISTS(SELECT 1 FROM sales_invoices WHERE shop_id=? AND id=?)",shop,id))
            throw new ResourceNotFoundException("Sales invoice not found.");
        return invoice(shop,id);
    }

    @Transactional(readOnly=true)
    public List<SalesResponses.Invoice> list(LocalDate from,LocalDate to) {
        UUID shop=scope.requireActiveShopId();
        if(from!=null && to!=null && from.isAfter(to)) throw new IllegalArgumentException("Start date must not be after end date.");
        StringBuilder sql = new StringBuilder("SELECT id FROM sales_invoices WHERE shop_id=?");
        List<Object> args = new ArrayList<>();
        args.add(shop);
        // Build only the predicates that are actually requested. This avoids PostgreSQL
        // trying to infer the type of an untyped nullable JDBC parameter.
        if (from != null) {
            sql.append(" AND invoice_date >= ?");
            args.add(java.sql.Date.valueOf(from));
        }
        if (to != null) {
            sql.append(" AND invoice_date <= ?");
            args.add(java.sql.Date.valueOf(to));
        }
        sql.append(" ORDER BY invoice_date DESC,created_at DESC LIMIT 250");
        return jdbc.query(sql.toString(), (rs,n)->invoice(shop,rs.getObject("id",UUID.class)), args.toArray());
    }

    private PreparedLine prepareLine(UUID shop,SalesRequests.SaleItemRequest item) {
        Map<String,Object> sku=one("""
            SELECT id,sku_code,display_name,base_unit_code,default_unit_code,selling_price,minimum_selling_price,gst_rate,tax_inclusive
            FROM skus WHERE shop_id=? AND id=? AND status='ACTIVE'
            """,shop,item.skuId());
        BigDecimal factor=unitFactor(shop,item.skuId(),item.unitCode(),(String)sku.get("base_unit_code"));
        BigDecimal defaultFactor=unitFactor(shop,item.skuId(),(String)sku.get("default_unit_code"),(String)sku.get("base_unit_code"));
        BigDecimal basePrice=((BigDecimal)sku.get("selling_price")).divide(defaultFactor,8,RoundingMode.HALF_UP);
        BigDecimal unitPrice=basePrice.multiply(factor).setScale(4,RoundingMode.HALF_UP);
        BigDecimal gross=money(unitPrice.multiply(item.quantity()));
        BigDecimal discount=money(item.discountAmount());
        if(discount.compareTo(gross)>0) throw new IllegalArgumentException("Line discount cannot exceed the gross amount.");
        BigDecimal taxable=gross.subtract(discount);
        BigDecimal minimum=(BigDecimal)sku.get("minimum_selling_price");
        if(minimum!=null) {
            BigDecimal minimumPerSelectedUnit=minimum.divide(defaultFactor,8,RoundingMode.HALF_UP).multiply(factor);
            BigDecimal effectivePerUnit=taxable.divide(item.quantity(),8,RoundingMode.HALF_UP);
            if(effectivePerUnit.compareTo(minimumPerSelectedUnit)<0)
                throw new ConflictException("The discounted selling price is below this SKU's minimum selling price.");
        }
        BigDecimal rate=(BigDecimal)sku.get("gst_rate");
        boolean inclusive=(Boolean)sku.get("tax_inclusive");
        BigDecimal tax=inclusive
            ? money(taxable.multiply(rate).divide(new BigDecimal("100").add(rate),8,RoundingMode.HALF_UP))
            : money(taxable.multiply(rate).divide(new BigDecimal("100"),8,RoundingMode.HALF_UP));
        BigDecimal lineTotal=inclusive?taxable:taxable.add(tax);
        BigDecimal baseQty=item.quantity().multiply(factor).setScale(6,RoundingMode.HALF_UP);
        return new PreparedLine(item.skuId(),(String)sku.get("sku_code"),(String)sku.get("display_name"),
            item.unitCode().trim().toUpperCase(Locale.ROOT),factor,item.quantity(),baseQty,unitPrice,gross,
            discount,rate,tax,money(lineTotal));
    }

    private BigDecimal unitFactor(UUID shop,UUID sku,String unit,String baseUnit) {
        String normalized=unit.trim().toUpperCase(Locale.ROOT);
        if(normalized.equals(baseUnit)) return BigDecimal.ONE;
        BigDecimal factor=jdbc.query("""
            SELECT to_base_factor FROM sku_unit_conversions
            WHERE shop_id=? AND sku_id=? AND upper(unit_code)=? AND active=true
            """,rs->rs.next()?rs.getBigDecimal(1):null,shop,sku,normalized);
        if(factor==null || factor.signum()<=0) throw new IllegalArgumentException("The selected selling unit is not configured for this SKU.");
        return factor;
    }

    private CostResult consumeForSale(UUID shop,UUID actor,UUID sku,UUID lineId,BigDecimal quantity,UUID invoiceId) {
        BigDecimal available=scalar("SELECT COALESCE((SELECT quantity_on_hand FROM inventory_balances WHERE shop_id=? AND sku_id=?),0)",shop,sku);
        if(available.compareTo(quantity)<0) throw new ConflictException("Insufficient stock. Negative inventory is blocked.");
        BigDecimal remaining=quantity;
        List<Map<String,Object>> batches=jdbc.queryForList("""
            SELECT id,remaining_quantity FROM inventory_batches WHERE shop_id=? AND sku_id=? AND remaining_quantity>0
            ORDER BY expiry_date NULLS LAST,received_date,id FOR UPDATE
            """,shop,sku);
        for(var batch:batches) {
            if(remaining.signum()==0) break;
            BigDecimal take=remaining.min((BigDecimal)batch.get("remaining_quantity"));
            jdbc.update("UPDATE inventory_batches SET remaining_quantity=remaining_quantity-? WHERE shop_id=? AND id=?",
                take,shop,batch.get("id"));
            jdbc.update("INSERT INTO sale_line_batch_allocations(shop_id,sales_invoice_item_id,batch_id,quantity) VALUES (?,?,?,?)",
                shop,lineId,batch.get("id"),take);
            remaining=remaining.subtract(take);
        }
        if(remaining.signum()>0) throw new ConflictException("Physical batches do not reconcile with the available balance.");
        BigDecimal costRemaining=quantity,totalCost=BigDecimal.ZERO;
        List<Map<String,Object>> layers=jdbc.queryForList("""
            SELECT id,remaining_quantity,unit_cost FROM inventory_cost_layers
            WHERE shop_id=? AND sku_id=? AND remaining_quantity>0 ORDER BY created_at,id FOR UPDATE
            """,shop,sku);
        for(var layer:layers) {
            if(costRemaining.signum()==0) break;
            BigDecimal take=costRemaining.min((BigDecimal)layer.get("remaining_quantity"));
            BigDecimal unitCost=(BigDecimal)layer.get("unit_cost");
            jdbc.update("UPDATE inventory_cost_layers SET remaining_quantity=remaining_quantity-? WHERE shop_id=? AND id=?",
                take,shop,layer.get("id"));
            jdbc.update("""
                INSERT INTO sale_line_cost_allocations(shop_id,sales_invoice_item_id,cost_layer_id,quantity,unit_cost)
                VALUES (?,?,?,?,?)
                """,shop,lineId,layer.get("id"),take,unitCost);
            totalCost=totalCost.add(take.multiply(unitCost));
            costRemaining=costRemaining.subtract(take);
        }
        if(costRemaining.signum()>0) throw new ConflictException("FIFO cost layers do not reconcile with physical stock.");
        BigDecimal cogs=money(totalCost);
        BigDecimal unit=cogs.divide(quantity,8,RoundingMode.HALF_UP);
        BigDecimal movementUnit=unit;
        jdbc.update("""
            INSERT INTO stock_movements(shop_id,sku_id,batch_id,movement_type,direction,quantity,unit_cost,total_cost,
              reference_type,reference_id,reason,created_by_user_id)
            VALUES (?,?,NULL,'SALE','OUT',?,?,?,'SALES_INVOICE',?,'Completed retail sale',?)
            """,shop,sku,quantity,movementUnit,cogs,invoiceId,actor);
        return new CostResult(cogs,unit);
    }

    private void refreshBalance(UUID shop,UUID sku) {
        jdbc.update("""
            INSERT INTO inventory_balances(shop_id,sku_id,quantity_on_hand,inventory_value)
            SELECT ?,?,COALESCE(SUM(remaining_quantity),0),COALESCE(SUM(remaining_quantity*unit_cost),0)
            FROM inventory_cost_layers WHERE shop_id=? AND sku_id=?
            ON CONFLICT(shop_id,sku_id) DO UPDATE SET quantity_on_hand=EXCLUDED.quantity_on_hand,
              inventory_value=EXCLUDED.inventory_value,updated_at=now()
            """,shop,sku,shop,sku);
    }

    private long nextInvoiceNumber(UUID shop,String fy) {
        return jdbc.queryForObject("""
            INSERT INTO sales_invoice_sequences(shop_id,financial_year,last_number) VALUES (?,?,1)
            ON CONFLICT(shop_id,financial_year) DO UPDATE SET last_number=sales_invoice_sequences.last_number+1
            RETURNING last_number
            """,Long.class,shop,fy);
    }
    private String financialYear(UUID shop,LocalDate date) {
        Integer start=jdbc.queryForObject("SELECT financial_year_start_month FROM shops WHERE id=?",Integer.class,shop);
        int startMonth=start==null?4:start;
        int first=date.getMonthValue()>=startMonth?date.getYear():date.getYear()-1;
        return first+"-"+String.format(Locale.ROOT,"%02d",(first+1)%100);
    }
    private SalesResponses.Invoice invoice(UUID shop,UUID id) {
        Map<String,Object> row=one("SELECT * FROM sales_invoices WHERE shop_id=? AND id=?",shop,id);
        List<SalesResponses.SaleItem> items=jdbc.query("""
            SELECT * FROM sales_invoice_items WHERE shop_id=? AND sales_invoice_id=? ORDER BY created_at,id
            """,(rs,n)->new SalesResponses.SaleItem(rs.getObject("id",UUID.class),rs.getObject("sku_id",UUID.class),
                rs.getString("sku_code_snapshot"),rs.getString("sku_name_snapshot"),rs.getString("unit_code"),
                rs.getBigDecimal("quantity"),rs.getBigDecimal("base_quantity"),rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("discount_amount"),rs.getBigDecimal("tax_rate"),rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("line_total"),rs.getBigDecimal("cogs_total")),shop,id);
        List<SalesResponses.Payment> payments=new ArrayList<>(jdbc.query("""
            SELECT * FROM sales_payments WHERE shop_id=? AND sales_invoice_id=? ORDER BY payment_date,created_at
            """,(rs,n)->new SalesResponses.Payment(rs.getObject("id",UUID.class),rs.getString("payment_number"),
                rs.getObject("payment_date",LocalDate.class),rs.getString("payment_method"),rs.getBigDecimal("amount"),
                rs.getString("reference_number")),shop,id));
        BigDecimal originalPaid=(BigDecimal)row.get("paid_amount");
        BigDecimal originalDue=(BigDecimal)row.get("due_amount");
        BigDecimal allocated=ZERO4,returned=ZERO4;
        UUID customer=(UUID)row.get("customer_id");
        if(customer!=null && originalDue.signum()>0) {
            List<Map<String,Object>> chargeRows=jdbc.queryForList("""
                SELECT id FROM customer_charges WHERE shop_id=? AND customer_id=?
                  AND reference_type='SALE' AND reference_id=?
                """,shop,customer,id);
            if(!chargeRows.isEmpty()) {
                UUID chargeId=(UUID)chargeRows.get(0).get("id");
                allocated=scalar("""
                    SELECT COALESCE(SUM(allocated_amount),0) FROM customer_payment_allocations
                    WHERE shop_id=? AND customer_charge_id=?
                    """,shop,chargeId);
                List<SalesResponses.Payment> laterPayments=jdbc.query("""
                    SELECT p.id,p.receipt_number,p.payment_date,p.payment_method,a.allocated_amount,p.reference_number
                    FROM customer_payment_allocations a
                    JOIN customer_payments p ON p.shop_id=a.shop_id AND p.id=a.customer_payment_id
                    WHERE a.shop_id=? AND a.customer_charge_id=? ORDER BY p.payment_date,p.created_at
                    """,(rs,n)->new SalesResponses.Payment(rs.getObject("id",UUID.class),rs.getString("receipt_number"),
                        rs.getObject("payment_date",LocalDate.class),rs.getString("payment_method"),
                        rs.getBigDecimal("allocated_amount"),rs.getString("reference_number")),shop,chargeId);
                payments.addAll(laterPayments);
            }
            returned=scalar("""
                SELECT COALESCE(SUM(cc.amount),0) FROM customer_charge_credits cc
                JOIN customer_charges c ON c.shop_id=cc.shop_id AND c.id=cc.customer_charge_id
                WHERE cc.shop_id=? AND c.reference_type='SALE' AND c.reference_id=?
                """,shop,id);
        }
        BigDecimal settlement=allocated.add(returned).min(originalDue);
        BigDecimal due=originalDue.subtract(settlement).max(ZERO4);
        BigDecimal paid=originalPaid.add(settlement);
        String status=due.signum()==0?"PAID":paid.signum()==0?"CREDIT":"PARTIALLY_PAID";
        return new SalesResponses.Invoice((UUID)row.get("id"),(String)row.get("invoice_number"),
            (String)row.get("financial_year"),customer,toLocalDate(row.get("invoice_date")),
            (BigDecimal)row.get("subtotal"),(BigDecimal)row.get("discount_total"),(BigDecimal)row.get("tax_total"),
            (BigDecimal)row.get("total_amount"),paid,due,status,items,payments,toInstant(row.get("created_at")));
    }

    private SalesResponses.SalesReturn salesReturn(UUID shop,UUID id) {
        Map<String,Object> row=one("SELECT * FROM sales_returns WHERE shop_id=? AND id=?",shop,id);
        List<SalesResponses.ReturnItem> items=jdbc.query("""
            SELECT * FROM sales_return_items WHERE shop_id=? AND sales_return_id=? ORDER BY created_at,id
            """,(rs,n)->new SalesResponses.ReturnItem(rs.getObject("id",UUID.class),
                rs.getObject("sales_invoice_item_id",UUID.class),rs.getBigDecimal("quantity"),
                rs.getBigDecimal("accepted_quantity"),rs.getBigDecimal("rejected_quantity"),
                rs.getBigDecimal("credit_amount")),shop,id);
        return new SalesResponses.SalesReturn((UUID)row.get("id"),(String)row.get("return_number"),
            (UUID)row.get("sales_invoice_id"),(LocalDate)row.get("return_date"),(String)row.get("reason_code"),
            (String)row.get("reason"),(BigDecimal)row.get("credit_amount"),items);
    }
    private String fingerprint(String value) {
        try {
            byte[] digest=java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch(java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable.",e);
        }
    }
    private LocalDate toLocalDate(Object value) {
        if(value instanceof LocalDate d) return d;
        if(value instanceof java.sql.Date d) return d.toLocalDate();
        throw new IllegalStateException("Unsupported date value: "+value);
    }
    private Instant toInstant(Object value) {
        if(value instanceof java.sql.Timestamp t) return t.toInstant();
        if(value instanceof java.time.OffsetDateTime t) return t.toInstant();
        if(value instanceof Instant t) return t;
        throw new IllegalStateException("Unsupported timestamp value: "+value);
    }
    private void lockCustomer(UUID shop,UUID customer) {
        if(jdbc.queryForList("SELECT id FROM customers WHERE shop_id=? AND id=? FOR UPDATE",shop,customer).isEmpty())
            throw new ResourceNotFoundException("Customer not found.");
    }
    private Map<String,Object> one(String sql,Object...args) {
        List<Map<String,Object>> rows=jdbc.queryForList(sql,args);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Requested sales record was not found.");
        return rows.get(0);
    }
    private boolean exists(String sql,Object...args) { return Boolean.TRUE.equals(jdbc.queryForObject(sql,Boolean.class,args)); }
    private BigDecimal scalar(String sql,Object...args) {
        BigDecimal v=jdbc.queryForObject(sql,BigDecimal.class,args); return v==null?ZERO6:v;
    }
    private BigDecimal money(BigDecimal v) { return v.setScale(4,RoundingMode.HALF_UP); }
    private String blank(String v) { return v==null||v.isBlank()?null:v.trim(); }
    private record PreparedLine(UUID skuId,String skuCode,String skuName,String unitCode,BigDecimal factor,
        BigDecimal quantity,BigDecimal baseQuantity,BigDecimal unitPrice,BigDecimal gross,BigDecimal discount,
        BigDecimal taxRate,BigDecimal tax,BigDecimal lineTotal) {}
    private record CostResult(BigDecimal total,BigDecimal unitCost) {}
    private record PreparedReturn(UUID invoiceItemId,UUID skuId,BigDecimal quantity,BigDecimal accepted,
        BigDecimal rejected,BigDecimal acceptedBase,BigDecimal rejectedBase,BigDecimal credit,BigDecimal cogsPerBase) {}
}
