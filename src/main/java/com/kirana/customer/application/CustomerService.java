package com.kirana.customer.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ConflictException;
import com.kirana.common.exception.ResourceNotFoundException;
import com.kirana.common.security.ShopScopeGuard;
import com.kirana.customer.api.CustomerRequests;
import com.kirana.customer.api.CustomerResponses;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

@Service
public class CustomerService {
    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard scope;
    private final AuditService audit;

    public CustomerService(JdbcTemplate jdbc,ShopScopeGuard scope,AuditService audit) {
        this.jdbc=jdbc; this.scope=scope; this.audit=audit;
    }

    @Transactional(readOnly=true)
    public List<CustomerResponses.CustomerView> list(String query,boolean includeArchived) {
        UUID shop=scope.requireActiveShopId();
        String q=query==null?"":query.trim();
        if(q.length()>100) throw new IllegalArgumentException("Search text cannot exceed 100 characters.");
        String status=includeArchived?"":" AND c.status='ACTIVE'";
        return jdbc.query("""
            SELECT c.* FROM customers c WHERE c.shop_id=? AND
            (lower(c.name) LIKE lower(?) OR COALESCE(c.phone,'') LIKE ?)
            """+status+" ORDER BY lower(c.name) LIMIT 250",
            (rs,n)->customerRow(shop,rs),shop,"%"+q+"%","%"+q+"%");
    }

    @Transactional(readOnly=true)
    public CustomerResponses.CustomerView get(UUID id) {
        UUID shop=scope.requireActiveShopId(); requireCustomer(shop,id);
        return customer(shop,id);
    }

    @Transactional
    public CustomerResponses.CustomerView create(UUID actor,CustomerRequests.CustomerRequest r) {
        UUID shop=scope.requireActiveShopId();
        String phone=normalizePhone(r.phone());
        if(phone!=null && exists("SELECT EXISTS(SELECT 1 FROM customers WHERE shop_id=? AND phone=? AND status='ACTIVE')",shop,phone))
            throw new ConflictException("An active customer with this phone number already exists.");
        UUID id=jdbc.queryForObject("""
            INSERT INTO customers(shop_id,name,phone,email,address,notes,credit_limit,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?) RETURNING id
            """,UUID.class,shop,r.name().trim(),phone,blank(r.email()),blank(r.address()),blank(r.notes()),r.creditLimit(),actor);
        audit.record(shop,actor,"CUSTOMER_CREATED","CUSTOMER",id,r.name().trim());
        return customer(shop,id);
    }

    @Transactional
    public CustomerResponses.CustomerView update(UUID actor,UUID id,CustomerRequests.CustomerRequest r) {
        UUID shop=scope.requireActiveShopId();
        lockCustomer(shop,id);
        CustomerResponses.CustomerView old=customer(shop,id);
        if(!"ACTIVE".equals(old.status())) throw new ConflictException("Archived customers cannot be edited.");
        String phone=normalizePhone(r.phone());
        if(phone!=null && exists("SELECT EXISTS(SELECT 1 FROM customers WHERE shop_id=? AND phone=? AND id<>? AND status='ACTIVE')",shop,phone,id))
            throw new ConflictException("An active customer with this phone number already exists.");
        if(r.creditLimit()!=null && old.outstanding().compareTo(r.creditLimit())>0)
            throw new ConflictException("Credit limit cannot be lower than the current outstanding balance.");
        jdbc.update("""
            UPDATE customers SET name=?,phone=?,email=?,address=?,notes=?,credit_limit=?,updated_at=now()
            WHERE shop_id=? AND id=?
            """,r.name().trim(),phone,blank(r.email()),blank(r.address()),blank(r.notes()),r.creditLimit(),shop,id);
        audit.record(shop,actor,"CUSTOMER_UPDATED","CUSTOMER",id,r.name().trim());
        return customer(shop,id);
    }

    @Transactional
    public void archive(UUID actor,UUID id) {
        UUID shop=scope.requireActiveShopId(); lockCustomer(shop,id);
        CustomerResponses.CustomerBalance b=balance(shop,id);
        if(b.outstanding().signum()!=0 || b.unallocatedCredit().signum()>0)
            throw new ConflictException("Customer cannot be archived while an outstanding balance or unallocated credit remains.");
        jdbc.update("UPDATE customers SET status='ARCHIVED',updated_at=now() WHERE shop_id=? AND id=?",shop,id);
        audit.record(shop,actor,"CUSTOMER_ARCHIVED","CUSTOMER",id,"Customer archived.");
    }

    @Transactional
    public CustomerResponses.ChargeView charge(UUID actor,UUID customerId,CustomerRequests.ChargeRequest r) {
        UUID shop=scope.requireActiveShopId(); lockCustomer(shop,customerId);
        Map<String,Object> customer=one("SELECT status,credit_limit FROM customers WHERE shop_id=? AND id=?",shop,customerId);
        if(!"ACTIVE".equals(customer.get("status"))) throw new ConflictException("Cannot add credit to an archived customer.");
        CustomerResponses.CustomerBalance current=balance(shop,customerId);
        BigDecimal newOutstanding=current.outstanding().add(r.amount());
        BigDecimal limit=(BigDecimal)customer.get("credit_limit");
        if(limit!=null && newOutstanding.compareTo(limit)>0)
            throw new ConflictException("This charge exceeds the customer's configured credit limit.");
        String ref=r.referenceType()==null||r.referenceType().isBlank()?"MANUAL_CREDIT":r.referenceType().trim().toUpperCase(Locale.ROOT);
        if(!List.of("MANUAL_CREDIT","SALE","ADJUSTMENT").contains(ref))
            throw new IllegalArgumentException("Unsupported charge reference type.");
        String number=number("CCH");
        UUID charge=jdbc.queryForObject("""
            INSERT INTO customer_charges(shop_id,customer_id,charge_number,charge_date,description,reference_type,reference_id,amount,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
            """,UUID.class,shop,customerId,number,r.chargeDate(),r.description().trim(),ref,r.referenceId(),r.amount(),actor);
        ledger(shop,customerId,"CHARGE",r.amount(),ZERO,ref,charge,r.description(),actor);
        audit.record(shop,actor,"CUSTOMER_CHARGE_RECORDED","CUSTOMER_CHARGE",charge,number);
        return chargeView(shop,charge);
    }

    @Transactional
    public CustomerResponses.PaymentView payment(UUID actor,UUID customerId,CustomerRequests.PaymentRequest r) {
        UUID shop=scope.requireActiveShopId(); lockCustomer(shop,customerId);
        Map<String,Object> customer=one("SELECT status FROM customers WHERE shop_id=? AND id=?",shop,customerId);
        if(!"ACTIVE".equals(customer.get("status"))) throw new ConflictException("Cannot record payment for an archived customer.");
        String method=r.paymentMethod().trim().toUpperCase(Locale.ROOT);
        if(!List.of("CASH","BANK","UPI","CHEQUE","OTHER").contains(method))
            throw new IllegalArgumentException("Unsupported payment method.");
        Set<UUID> chargeIds=new HashSet<>();
        BigDecimal allocated=ZERO;
        for(var a:r.allocations()) {
            if(!chargeIds.add(a.chargeId())) throw new IllegalArgumentException("A charge can appear only once in a payment allocation.");
            allocated=allocated.add(a.amount());
        }
        if(allocated.compareTo(r.amount())>0) throw new ConflictException("Allocated amount cannot exceed the payment amount.");
        String receipt=number("CR");
        UUID payment=jdbc.queryForObject("""
            INSERT INTO customer_payments(shop_id,customer_id,receipt_number,payment_date,payment_method,amount,reference_number,notes,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
            """,UUID.class,shop,customerId,receipt,r.paymentDate(),method,r.amount(),blank(r.referenceNumber()),blank(r.notes()),actor);
        ledger(shop,customerId,"PAYMENT",ZERO,r.amount(),"PAYMENT",payment,
                "Customer payment received ("+method+")",actor);
        for(var a:r.allocations()) {
            Map<String,Object> charge=one("""
                SELECT id,amount FROM customer_charges WHERE shop_id=? AND customer_id=? AND id=? FOR UPDATE
                """,shop,customerId,a.chargeId());
            BigDecimal paid=scalar("""
                SELECT COALESCE((SELECT SUM(allocated_amount) FROM customer_payment_allocations
                                 WHERE shop_id=? AND customer_charge_id=?),0)
                     + COALESCE((SELECT SUM(amount) FROM customer_charge_credits
                                 WHERE shop_id=? AND customer_charge_id=?),0)
                """,shop,a.chargeId(),shop,a.chargeId());
            BigDecimal outstanding=((BigDecimal)charge.get("amount")).subtract(paid);
            if(a.amount().compareTo(outstanding)>0)
                throw new ConflictException("Allocation exceeds the selected charge's outstanding amount.");
            jdbc.update("""
                INSERT INTO customer_payment_allocations(shop_id,customer_payment_id,customer_charge_id,allocated_amount)
                VALUES (?,?,?,?)
                """,shop,payment,a.chargeId(),a.amount());
        }
        audit.record(shop,actor,"CUSTOMER_PAYMENT_RECORDED","CUSTOMER_PAYMENT",payment,receipt);
        return paymentView(shop,payment);
    }

    @Transactional(readOnly=true)
    public CustomerResponses.CustomerBalance balance(UUID customerId) {
        UUID shop=scope.requireActiveShopId(); requireCustomer(shop,customerId);
        return balance(shop,customerId);
    }

    @Transactional(readOnly=true)
    public List<CustomerResponses.ChargeView> charges(UUID customerId) {
        UUID shop=scope.requireActiveShopId(); requireCustomer(shop,customerId);
        return jdbc.query("""
            SELECT c.id,c.charge_number,c.charge_date,c.description,c.reference_type,c.reference_id,c.amount,
              COALESCE(SUM(a.allocated_amount),0)+COALESCE((SELECT SUM(cc.amount) FROM customer_charge_credits cc
                WHERE cc.shop_id=c.shop_id AND cc.customer_charge_id=c.id),0) paid
            FROM customer_charges c LEFT JOIN customer_payment_allocations a
              ON a.shop_id=c.shop_id AND a.customer_charge_id=c.id
            WHERE c.shop_id=? AND c.customer_id=?
            GROUP BY c.id ORDER BY c.charge_date DESC,c.created_at DESC
            """,(rs,n)->{
                BigDecimal amount=rs.getBigDecimal("amount"),paid=rs.getBigDecimal("paid");
                return new CustomerResponses.ChargeView(rs.getObject("id",UUID.class),rs.getString("charge_number"),
                    rs.getObject("charge_date",java.time.LocalDate.class),rs.getString("description"),
                    rs.getString("reference_type"),rs.getObject("reference_id",UUID.class),amount,paid,amount.subtract(paid));
            },shop,customerId);
    }

    @Transactional(readOnly=true)
    public List<CustomerResponses.PaymentView> payments(UUID customerId) {
        UUID shop=scope.requireActiveShopId(); requireCustomer(shop,customerId);
        return jdbc.query("""
            SELECT p.id,p.receipt_number,p.payment_date,p.payment_method,p.amount,p.reference_number,
              COALESCE(SUM(a.allocated_amount),0) allocated
            FROM customer_payments p LEFT JOIN customer_payment_allocations a
              ON a.shop_id=p.shop_id AND a.customer_payment_id=p.id
            WHERE p.shop_id=? AND p.customer_id=?
            GROUP BY p.id ORDER BY p.payment_date DESC,p.created_at DESC
            """,(rs,n)->{
                BigDecimal amount=rs.getBigDecimal("amount"),allocated=rs.getBigDecimal("allocated");
                return new CustomerResponses.PaymentView(rs.getObject("id",UUID.class),rs.getString("receipt_number"),
                    rs.getObject("payment_date",java.time.LocalDate.class),rs.getString("payment_method"),
                    amount,allocated,amount.subtract(allocated),rs.getString("reference_number"));
            },shop,customerId);
    }

    @Transactional(readOnly=true)
    public List<CustomerResponses.LedgerEntry> ledger(UUID customerId) {
        UUID shop=scope.requireActiveShopId(); requireCustomer(shop,customerId);
        List<CustomerResponses.LedgerEntry> rows=jdbc.query("""
            SELECT id,entry_type,debit_amount,credit_amount,reference_type,reference_id,description,created_at
            FROM customer_ledger_entries WHERE shop_id=? AND customer_id=? ORDER BY created_at,id
            """,(rs,n)->new CustomerResponses.LedgerEntry(rs.getObject("id",UUID.class),rs.getString("entry_type"),
                rs.getBigDecimal("debit_amount"),rs.getBigDecimal("credit_amount"),rs.getString("reference_type"),
                rs.getObject("reference_id",UUID.class),rs.getString("description"),
                rs.getTimestamp("created_at").toInstant(),ZERO),shop,customerId);
        BigDecimal running=ZERO;
        List<CustomerResponses.LedgerEntry> result=new ArrayList<>();
        for(var e:rows) {
            running=running.add(e.debitAmount()).subtract(e.creditAmount());
            result.add(new CustomerResponses.LedgerEntry(e.id(),e.entryType(),e.debitAmount(),e.creditAmount(),
                e.referenceType(),e.referenceId(),e.description(),e.createdAt(),running));
        }
        return result;
    }

    private CustomerResponses.CustomerView customer(UUID shop,UUID id) {
        return jdbc.queryForObject("SELECT * FROM customers WHERE shop_id=? AND id=?",
            (rs,n)->customerRow(shop,rs),shop,id);
    }
    private CustomerResponses.CustomerView customerRow(UUID shop,ResultSet rs) throws SQLException {
        UUID id=rs.getObject("id",UUID.class);
        CustomerResponses.CustomerBalance b=balance(shop,id);
        BigDecimal limit=rs.getBigDecimal("credit_limit");
        BigDecimal available=limit==null?null:limit.subtract(b.outstanding().max(ZERO)).max(ZERO);
        return new CustomerResponses.CustomerView(id,rs.getString("name"),rs.getString("phone"),rs.getString("email"),
            rs.getString("address"),rs.getString("notes"),limit,rs.getString("status"),b.outstanding(),available,
            rs.getTimestamp("created_at").toInstant(),rs.getTimestamp("updated_at").toInstant());
    }
    private CustomerResponses.CustomerBalance balance(UUID shop,UUID customer) {
        BigDecimal debit=scalar("SELECT COALESCE(SUM(debit_amount),0) FROM customer_ledger_entries WHERE shop_id=? AND customer_id=?",shop,customer);
        BigDecimal credit=scalar("SELECT COALESCE(SUM(credit_amount),0) FROM customer_ledger_entries WHERE shop_id=? AND customer_id=?",shop,customer);
        BigDecimal paymentCredit=scalar("""
            SELECT COALESCE(SUM(p.amount),0)-COALESCE(SUM(a.allocated),0)
            FROM customer_payments p LEFT JOIN
              (SELECT customer_payment_id,SUM(allocated_amount) allocated FROM customer_payment_allocations
               WHERE shop_id=? GROUP BY customer_payment_id) a ON a.customer_payment_id=p.id
            WHERE p.shop_id=? AND p.customer_id=?
            """,shop,shop,customer).max(ZERO);
        BigDecimal returnCredit=scalar("""
            SELECT COALESCE(SUM(sr.credit_amount),0)-COALESCE(SUM(cc.amount),0)
            FROM sales_returns sr
            LEFT JOIN customer_charge_credits cc ON cc.shop_id=sr.shop_id AND cc.sales_return_id=sr.id
            JOIN sales_invoices si ON si.shop_id=sr.shop_id AND si.id=sr.sales_invoice_id
            WHERE sr.shop_id=? AND si.customer_id=?
            """,shop,customer).max(ZERO);
        BigDecimal unallocated=paymentCredit.add(returnCredit);
        return new CustomerResponses.CustomerBalance(customer,debit,credit,debit.subtract(credit),unallocated);
    }
    private CustomerResponses.ChargeView chargeView(UUID shop,UUID id) {
        return jdbc.queryForObject("""
            SELECT c.id,c.charge_number,c.charge_date,c.description,c.reference_type,c.reference_id,c.amount,
              COALESCE(SUM(a.allocated_amount),0)+COALESCE((SELECT SUM(cc.amount) FROM customer_charge_credits cc
                WHERE cc.shop_id=c.shop_id AND cc.customer_charge_id=c.id),0) paid
            FROM customer_charges c LEFT JOIN customer_payment_allocations a
              ON a.shop_id=c.shop_id AND a.customer_charge_id=c.id
            WHERE c.shop_id=? AND c.id=? GROUP BY c.id
            """,(rs,n)->{
                BigDecimal amount=rs.getBigDecimal("amount"),paid=rs.getBigDecimal("paid");
                return new CustomerResponses.ChargeView(rs.getObject("id",UUID.class),rs.getString("charge_number"),
                    rs.getObject("charge_date",java.time.LocalDate.class),rs.getString("description"),
                    rs.getString("reference_type"),rs.getObject("reference_id",UUID.class),amount,paid,amount.subtract(paid));
            },shop,id);
    }
    private CustomerResponses.PaymentView paymentView(UUID shop,UUID id) {
        return jdbc.queryForObject("""
            SELECT p.id,p.receipt_number,p.payment_date,p.payment_method,p.amount,p.reference_number,
              COALESCE(SUM(a.allocated_amount),0) allocated
            FROM customer_payments p LEFT JOIN customer_payment_allocations a
              ON a.shop_id=p.shop_id AND a.customer_payment_id=p.id
            WHERE p.shop_id=? AND p.id=? GROUP BY p.id
            """,(rs,n)->{
                BigDecimal amount=rs.getBigDecimal("amount"),allocated=rs.getBigDecimal("allocated");
                return new CustomerResponses.PaymentView(rs.getObject("id",UUID.class),rs.getString("receipt_number"),
                    rs.getObject("payment_date",java.time.LocalDate.class),rs.getString("payment_method"),
                    amount,allocated,amount.subtract(allocated),rs.getString("reference_number"));
            },shop,id);
    }
    private void ledger(UUID shop,UUID customer,String type,BigDecimal debit,BigDecimal credit,
                        String refType,UUID refId,String description,UUID actor) {
        jdbc.update("""
            INSERT INTO customer_ledger_entries(shop_id,customer_id,entry_type,debit_amount,credit_amount,
                reference_type,reference_id,description,created_by_user_id)
            VALUES (?,?,?,?,?,?,?,?,?)
            """,shop,customer,type,debit,credit,refType,refId,description,actor);
    }
    private void lockCustomer(UUID shop,UUID id) {
        if(jdbc.queryForList("SELECT id FROM customers WHERE shop_id=? AND id=? FOR UPDATE",shop,id).isEmpty())
            throw new ResourceNotFoundException("Customer not found.");
    }
    private void requireCustomer(UUID shop,UUID id) {
        if(!exists("SELECT EXISTS(SELECT 1 FROM customers WHERE shop_id=? AND id=?)",shop,id))
            throw new ResourceNotFoundException("Customer not found.");
    }
    private Map<String,Object> one(String sql,Object...args) {
        List<Map<String,Object>> rows=jdbc.queryForList(sql,args);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Customer record not found.");
        return rows.get(0);
    }
    private boolean exists(String sql,Object...args) { return Boolean.TRUE.equals(jdbc.queryForObject(sql,Boolean.class,args)); }
    private BigDecimal scalar(String sql,Object...args) {
        BigDecimal v=jdbc.queryForObject(sql,BigDecimal.class,args); return v==null?ZERO:v;
    }
    private String number(String prefix) { return prefix+"-"+UUID.randomUUID().toString().substring(0,12).toUpperCase(Locale.ROOT); }
    private String normalizePhone(String phone) {
        if(phone==null||phone.isBlank()) return null;
        String p=phone.replaceAll("[() -]","");
        return p.isBlank()?null:p;
    }
    private String blank(String s) { return s==null||s.isBlank()?null:s.trim(); }
}
