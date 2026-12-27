package com.kirana.businessinsights.application;

import com.kirana.common.security.ShopScopeGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class BusinessInsightsService {
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard shopScope;

    public BusinessInsightsService(JdbcTemplate jdbc, ShopScopeGuard shopScope) {
        this.jdbc = jdbc;
        this.shopScope = shopScope;
    }

    public List<Map<String, Object>> customerInsights(LocalDate from, LocalDate to, int limit) {
        validateRange(from, to);
        validateLimit(limit);
        UUID shop = shopScope.requireActiveShopId();
        return jdbc.queryForList("""
            WITH sales AS (
                SELECT i.customer_id, COUNT(DISTINCT i.id) invoice_count,
                       SUM(i.total_amount) gross_sales,
                       SUM(i.discount_total) discounts,
                       MAX(i.invoice_date) last_purchase_date
                FROM sales_invoices i
                WHERE i.shop_id=? AND i.customer_id IS NOT NULL
                  AND i.invoice_date BETWEEN ? AND ?
                  AND i.status IN ('PAID','PARTIALLY_PAID','CREDIT','RETURNED')
                GROUP BY i.customer_id
            ), credits AS (
                SELECT i.customer_id, SUM(r.credit_amount) return_credits
                FROM sales_returns r
                JOIN sales_invoices i ON i.shop_id=r.shop_id AND i.id=r.sales_invoice_id
                WHERE r.shop_id=? AND i.customer_id IS NOT NULL AND r.return_date BETWEEN ? AND ?
                GROUP BY i.customer_id
            ), balances AS (
                SELECT customer_id, SUM(debit_amount-credit_amount) outstanding
                FROM customer_ledger_entries WHERE shop_id=? GROUP BY customer_id
            )
            SELECT c.id customer_id,c.name customer_name,c.phone,
                   COALESCE(s.invoice_count,0) invoice_count,
                   COALESCE(s.gross_sales,0) gross_sales,
                   COALESCE(s.discounts,0) discounts,
                   COALESCE(cr.return_credits,0) return_credits,
                   COALESCE(s.gross_sales,0)-COALESCE(cr.return_credits,0) net_sales,
                   COALESCE(b.outstanding,0) outstanding_balance,
                   s.last_purchase_date
            FROM customers c
            LEFT JOIN sales s ON s.customer_id=c.id
            LEFT JOIN credits cr ON cr.customer_id=c.id
            LEFT JOIN balances b ON b.customer_id=c.id
            WHERE c.shop_id=? AND c.status='ACTIVE' AND s.customer_id IS NOT NULL
            ORDER BY net_sales DESC,c.name LIMIT ?
            """, shop, Date.valueOf(from), Date.valueOf(to), shop, Date.valueOf(from),
                Date.valueOf(to), shop, shop, limit);
    }

    public List<Map<String, Object>> supplierPerformance(LocalDate from, LocalDate to, int limit) {
        validateRange(from, to);
        validateLimit(limit);
        UUID shop = shopScope.requireActiveShopId();
        return jdbc.queryForList("""
            WITH invoices AS (
                SELECT supplier_id, COUNT(*) invoice_count, SUM(total_amount) invoiced_amount
                FROM purchase_invoices WHERE shop_id=? AND invoice_date BETWEEN ? AND ?
                GROUP BY supplier_id
            ), returns AS (
                SELECT supplier_id,SUM(credit_amount) return_credits
                FROM purchase_returns WHERE shop_id=? AND posting_status='POSTED' AND return_date BETWEEN ? AND ?
                GROUP BY supplier_id
            ), payments AS (
                SELECT supplier_id,SUM(amount) paid_amount
                FROM supplier_payments WHERE shop_id=? AND payment_date BETWEEN ? AND ?
                GROUP BY supplier_id
            ), order_lines AS (
                SELECT po.id order_id,po.shop_id,po.supplier_id,po.ordered_at,po.created_at,
                       SUM(poi.ordered_quantity*poi.conversion_to_base) ordered_base_quantity,
                       SUM(poi.accepted_quantity*poi.conversion_to_base) accepted_base_quantity
                FROM purchase_orders po
                LEFT JOIN purchase_order_items poi ON poi.shop_id=po.shop_id AND poi.purchase_order_id=po.id
                WHERE po.shop_id=? AND po.status<>'CANCELLED'
                GROUP BY po.id,po.shop_id,po.supplier_id,po.ordered_at,po.created_at
            ), receipt_dates AS (
                SELECT shop_id,purchase_order_id,MAX(received_at) latest_received_at
                FROM goods_receipts GROUP BY shop_id,purchase_order_id
            ), delivery AS (
                SELECT ol.supplier_id,COUNT(*) order_count,
                       AVG(EXTRACT(EPOCH FROM (rd.latest_received_at-ol.ordered_at))/86400.0)
                           FILTER (WHERE ol.ordered_at IS NOT NULL AND rd.latest_received_at IS NOT NULL) average_delivery_days,
                       SUM(ol.ordered_base_quantity) ordered_base_quantity,
                       SUM(ol.accepted_base_quantity) accepted_base_quantity
                FROM order_lines ol
                LEFT JOIN receipt_dates rd ON rd.shop_id=ol.shop_id AND rd.purchase_order_id=ol.order_id
                WHERE COALESCE(rd.latest_received_at::date,ol.created_at::date) BETWEEN ? AND ?
                GROUP BY ol.supplier_id
            )
            SELECT s.id supplier_id,s.name supplier_name,
                   COALESCE(i.invoice_count,0) invoice_count,
                   COALESCE(i.invoiced_amount,0) invoiced_amount,
                   COALESCE(r.return_credits,0) return_credits,
                   COALESCE(i.invoiced_amount,0)-COALESCE(r.return_credits,0) net_purchase_value,
                   COALESCE(p.paid_amount,0) paid_amount,
                   COALESCE(d.order_count,0) order_count,
                   ROUND(d.average_delivery_days::numeric,2) average_delivery_days,
                   CASE WHEN COALESCE(d.ordered_base_quantity,0)=0 THEN NULL
                        ELSE ROUND(100*d.accepted_base_quantity/d.ordered_base_quantity,2) END acceptance_rate_percent
            FROM suppliers s
            LEFT JOIN invoices i ON i.supplier_id=s.id
            LEFT JOIN returns r ON r.supplier_id=s.id
            LEFT JOIN payments p ON p.supplier_id=s.id
            LEFT JOIN delivery d ON d.supplier_id=s.id
            WHERE s.shop_id=? AND s.status='ACTIVE'
              AND (i.supplier_id IS NOT NULL OR d.supplier_id IS NOT NULL)
            ORDER BY net_purchase_value DESC,s.name LIMIT ?
            """, shop, Date.valueOf(from), Date.valueOf(to), shop, Date.valueOf(from), Date.valueOf(to),
                shop, Date.valueOf(from), Date.valueOf(to), shop, Date.valueOf(from), Date.valueOf(to), shop, limit);
    }

    public List<Map<String, Object>> purchasePlan(int salesLookbackDays, int targetCoverageDays, int limit) {
        validateDays(salesLookbackDays, 7, 365, "salesLookbackDays");
        validateDays(targetCoverageDays, 1, 180, "targetCoverageDays");
        validateLimit(limit);
        UUID shop = shopScope.requireActiveShopId();
        LocalDate today = LocalDate.now();
        LocalDate since = today.minusDays(salesLookbackDays);
        return jdbc.queryForList("""
            WITH demand AS (
                SELECT li.sku_id,
                       SUM(GREATEST(li.base_quantity-COALESCE(ret.accepted_base,0),0)) sold_base_quantity
                FROM sales_invoice_items li
                JOIN sales_invoices si ON si.shop_id=li.shop_id AND si.id=li.sales_invoice_id
                LEFT JOIN LATERAL (
                    SELECT SUM(sri.accepted_quantity*li.conversion_to_base) accepted_base
                    FROM sales_return_items sri
                    JOIN sales_returns sr ON sr.shop_id=sri.shop_id AND sr.id=sri.sales_return_id
                    WHERE sri.shop_id=li.shop_id AND sri.sales_invoice_item_id=li.id
                      AND sr.return_date>=?
                ) ret ON TRUE
                WHERE li.shop_id=? AND si.invoice_date BETWEEN ? AND ?
                  AND si.status IN ('PAID','PARTIALLY_PAID','CREDIT','RETURNED')
                GROUP BY li.sku_id
            ), latest_supplier_cost AS (
                SELECT DISTINCT ON (pii.sku_id) pii.sku_id,pi.supplier_id,sup.name supplier_name,
                       pii.landed_cost_per_base_unit,pi.invoice_date
                FROM purchase_invoice_items pii
                JOIN purchase_invoices pi ON pi.shop_id=pii.shop_id AND pi.id=pii.purchase_invoice_id
                JOIN suppliers sup ON sup.shop_id=pi.shop_id AND sup.id=pi.supplier_id
                WHERE pii.shop_id=? AND sup.status='ACTIVE'
                ORDER BY pii.sku_id,pi.invoice_date DESC,pii.created_at DESC
            )
            SELECT s.id sku_id,s.sku_code,s.display_name sku_name,s.base_unit_code,
                   COALESCE(b.quantity_on_hand,0) quantity_on_hand,
                   COALESCE(d.sold_base_quantity,0) sold_quantity_in_period,
                   ROUND((COALESCE(d.sold_base_quantity,0)/?::numeric)::numeric,6) average_daily_demand,
                   r.reorder_level,
                   ROUND((GREATEST(COALESCE(d.sold_base_quantity,0)/?::numeric*?::numeric,COALESCE(r.reorder_level,0))
                         -COALESCE(b.quantity_on_hand,0))::numeric,6) suggested_order_quantity,
                   lc.supplier_id suggested_supplier_id,lc.supplier_name suggested_supplier_name,
                   lc.landed_cost_per_base_unit latest_landed_cost_per_base_unit,
                   lc.invoice_date latest_supplier_invoice_date
            FROM skus s
            LEFT JOIN inventory_balances b ON b.shop_id=s.shop_id AND b.sku_id=s.id
            LEFT JOIN demand d ON d.sku_id=s.id
            LEFT JOIN inventory_reorder_settings r ON r.shop_id=s.shop_id AND r.sku_id=s.id
            LEFT JOIN latest_supplier_cost lc ON lc.sku_id=s.id
            WHERE s.shop_id=? AND s.status='ACTIVE'
              AND (COALESCE(r.reorder_level,0)>0 OR COALESCE(d.sold_base_quantity,0)>0)
              AND GREATEST(COALESCE(d.sold_base_quantity,0)/?::numeric*?::numeric,COALESCE(r.reorder_level,0))
                    > COALESCE(b.quantity_on_hand,0)
            ORDER BY suggested_order_quantity DESC,s.display_name LIMIT ?
            """, Date.valueOf(since), shop, Date.valueOf(since), Date.valueOf(today), shop,
                (double) salesLookbackDays, (double) salesLookbackDays, (double) targetCoverageDays,
                shop, (double) salesLookbackDays, (double) targetCoverageDays, limit);
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) throw new IllegalArgumentException("A valid date range is required");
        if (to.isAfter(LocalDate.now().plusDays(1))) throw new IllegalArgumentException("End date cannot be in the future");
        if (from.isBefore(to.minusYears(3))) throw new IllegalArgumentException("Date range cannot exceed three years");
    }

    private void validateDays(int days, int min, int max, String name) {
        if (days < min || days > max) throw new IllegalArgumentException(name + " must be between " + min + " and " + max);
    }

    private void validateLimit(int limit) {
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("limit must be between 1 and 100");
    }
}
