package com.kirana.analytics.application;

import com.kirana.common.security.ShopScopeGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class FinancialReportService {
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard shopScope;

    public FinancialReportService(JdbcTemplate jdbc, ShopScopeGuard shopScope) {
        this.jdbc = jdbc;
        this.shopScope = shopScope;
    }

    public Map<String, Object> profitAndLoss(LocalDate from, LocalDate to) {
        UUID shopId = shopScope.requireActiveShopId();
        Map<String, Object> sales = jdbc.queryForMap("""
            SELECT COALESCE(SUM(CASE
                     WHEN li.line_total = li.gross_amount - li.discount_amount
                       THEN li.gross_amount - li.discount_amount - li.tax_amount
                     ELSE li.gross_amount - li.discount_amount END),0) sales_before_returns,
                   COALESCE((SELECT SUM(r.credit_amount) FROM sales_returns r WHERE r.shop_id=? AND r.return_date BETWEEN ? AND ?),0) sales_returns,
                   COALESCE(SUM(li.discount_amount),0) discounts,
                   COALESCE(SUM(li.tax_amount),0) tax_collected
            FROM sales_invoice_items li JOIN sales_invoices i ON i.shop_id=li.shop_id AND i.id=li.sales_invoice_id
            WHERE li.shop_id=? AND i.invoice_date BETWEEN ? AND ?
            """, shopId, Date.valueOf(from), Date.valueOf(to), shopId, Date.valueOf(from), Date.valueOf(to));
        BigDecimal taxReversed = scalar("""
            SELECT COALESCE(SUM((ri.accepted_quantity / NULLIF(li.quantity,0)) * li.tax_amount),0)
            FROM sales_return_items ri JOIN sales_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sales_return_id
            JOIN sales_invoice_items li ON li.shop_id=ri.shop_id AND li.id=ri.sales_invoice_item_id
            WHERE ri.shop_id=? AND r.return_date BETWEEN ? AND ?
            """, shopId, Date.valueOf(from), Date.valueOf(to));
        BigDecimal cogs = scalar("""
            SELECT COALESCE(SUM(li.cogs_total),0) - COALESCE((
              SELECT SUM(ri.accepted_quantity * li2.conversion_to_base * li2.cogs_per_base_unit)
              FROM sales_return_items ri JOIN sales_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sales_return_id
              JOIN sales_invoice_items li2 ON li2.shop_id=ri.shop_id AND li2.id=ri.sales_invoice_item_id
              WHERE ri.shop_id=? AND r.return_date BETWEEN ? AND ?
            ),0) FROM sales_invoice_items li JOIN sales_invoices i ON i.shop_id=li.shop_id AND i.id=li.sales_invoice_id
            WHERE li.shop_id=? AND i.invoice_date BETWEEN ? AND ?
            """, shopId, Date.valueOf(from), Date.valueOf(to), shopId, Date.valueOf(from), Date.valueOf(to));
        BigDecimal expenseTotal = scalar("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE shop_id=? AND expense_date BETWEEN ? AND ?",
                shopId, Date.valueOf(from), Date.valueOf(to));
        BigDecimal returns = decimal(sales.get("sales_returns"));
        BigDecimal netTax = decimal(sales.get("tax_collected")).subtract(taxReversed);
        BigDecimal salesBeforeReturns = decimal(sales.get("sales_before_returns"));
        BigDecimal netSales = salesBeforeReturns.subtract(returns.subtract(taxReversed));
        BigDecimal reportedCogs = cogs;
        BigDecimal grossProfit = netSales.subtract(reportedCogs);
        return Map.ofEntries(Map.entry("periodFrom", from), Map.entry("periodTo", to),
                Map.entry("salesBeforeReturns", salesBeforeReturns), Map.entry("salesReturns", returns),
                Map.entry("discounts", decimal(sales.get("discounts"))), Map.entry("taxCollected", netTax),
                Map.entry("netSales", netSales), Map.entry("costOfGoodsSold", reportedCogs),
                Map.entry("grossProfit", grossProfit), Map.entry("operatingExpenses", expenseTotal),
                Map.entry("netOperatingResult", grossProfit.subtract(expenseTotal)),
                Map.entry("basis", "Invoice-date sales and expense-date expenses; returns by return date. Tax collected is shown separately and is not treated as revenue."));
    }

    public Map<String, Object> dashboard(LocalDate from, LocalDate to) {
        UUID shopId = shopScope.requireActiveShopId();
        Map<String,Object> pnl = profitAndLoss(from,to);
        Map<String,Object> payments = jdbc.queryForMap("""
            SELECT COALESCE(SUM(CASE WHEN direction='IN' THEN amount ELSE 0 END),0) "cashIn",
                   COALESCE(SUM(CASE WHEN direction='OUT' THEN amount ELSE 0 END),0) "cashOut"
            FROM cashbook_entries WHERE shop_id=? AND entry_date BETWEEN ? AND ?
            """, shopId, Date.valueOf(from), Date.valueOf(to));
        BigDecimal stockValue = scalar("SELECT COALESCE(SUM(inventory_value),0) FROM inventory_balances WHERE shop_id=?", shopId);
        BigDecimal stockUnits = scalar("SELECT COALESCE(SUM(quantity_on_hand),0) FROM inventory_balances WHERE shop_id=?", shopId);
        return Map.of("periodFrom",from,"periodTo",to,"profitAndLoss",pnl,
                "cashIn",decimal(payments.get("cashIn")),"cashOut",decimal(payments.get("cashOut")),
                "netCashMovement",decimal(payments.get("cashIn")).subtract(decimal(payments.get("cashOut"))),
                "inventoryValue",stockValue,"inventoryUnits",stockUnits);
    }

    public List<Map<String,Object>> dailyTrend(LocalDate from, LocalDate to) {
        UUID shopId = shopScope.requireActiveShopId();
        return jdbc.queryForList("""
            WITH days AS (SELECT generate_series(?::date,?::date,interval '1 day')::date AS day_date),
            sales AS (
                SELECT i.invoice_date AS day_date,
                       SUM(CASE
                           WHEN li.line_total = li.gross_amount - li.discount_amount
                             THEN li.gross_amount - li.discount_amount - li.tax_amount
                           ELSE li.gross_amount - li.discount_amount END) AS amount
                FROM sales_invoice_items li
                JOIN sales_invoices i ON i.shop_id=li.shop_id AND i.id=li.sales_invoice_id
                WHERE li.shop_id=? AND i.invoice_date BETWEEN ? AND ?
                GROUP BY i.invoice_date
            ),
            returns AS (
                SELECT r.return_date AS day_date,
                       SUM(ri.credit_amount - ((ri.accepted_quantity / NULLIF(li.quantity,0)) * li.tax_amount)) AS amount
                FROM sales_return_items ri
                JOIN sales_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sales_return_id
                JOIN sales_invoice_items li ON li.shop_id=ri.shop_id AND li.id=ri.sales_invoice_item_id
                WHERE ri.shop_id=? AND r.return_date BETWEEN ? AND ?
                GROUP BY r.return_date
            ),
            expenses AS (
                SELECT expense_date AS day_date,SUM(amount) AS amount
                FROM expenses WHERE shop_id=? AND expense_date BETWEEN ? AND ?
                GROUP BY expense_date
            )
            SELECT to_char(d.day_date, 'YYYY-MM-DD') AS day,
                   COALESCE(s.amount,0) - COALESCE(ret.amount,0) AS net_sales,
                   COALESCE(s.amount,0) - COALESCE(ret.amount,0) AS gross_sales,
                   COALESCE(e.amount,0) AS expenses
            FROM days d
            LEFT JOIN sales s ON s.day_date=d.day_date
            LEFT JOIN returns ret ON ret.day_date=d.day_date
            LEFT JOIN expenses e ON e.day_date=d.day_date
            ORDER BY d.day_date
            """, Date.valueOf(from), Date.valueOf(to),
                shopId, Date.valueOf(from), Date.valueOf(to),
                shopId, Date.valueOf(from), Date.valueOf(to),
                shopId, Date.valueOf(from), Date.valueOf(to));
    }

    public List<Map<String,Object>> topProducts(LocalDate from, LocalDate to, int limit) {
        UUID shopId = shopScope.requireActiveShopId();
        return jdbc.queryForList("""
            SELECT li.sku_id,li.sku_code_snapshot sku_code,li.sku_name_snapshot product_name,
              SUM(li.quantity) sold_quantity,
              SUM(CASE WHEN li.line_total = li.gross_amount - li.discount_amount
                    THEN li.gross_amount - li.discount_amount - li.tax_amount
                    ELSE li.gross_amount - li.discount_amount END)
                - COALESCE(SUM(ri.credit_amount-ri.returned_tax),0) net_sales,
              SUM(li.cogs_total)-COALESCE(SUM(ri.returned_cogs),0) net_cogs
            FROM sales_invoice_items li JOIN sales_invoices i ON i.shop_id=li.shop_id AND i.id=li.sales_invoice_id
            LEFT JOIN (SELECT ri.sales_invoice_item_id,SUM(ri.credit_amount) credit_amount,
                 SUM(ri.accepted_quantity*li2.conversion_to_base*li2.cogs_per_base_unit) returned_cogs,
                 SUM((ri.accepted_quantity / NULLIF(li2.quantity,0))*li2.tax_amount) returned_tax
              FROM sales_return_items ri JOIN sales_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sales_return_id
              JOIN sales_invoice_items li2 ON li2.shop_id=ri.shop_id AND li2.id=ri.sales_invoice_item_id
              WHERE ri.shop_id=? AND r.return_date BETWEEN ? AND ? GROUP BY ri.sales_invoice_item_id) ri
              ON ri.sales_invoice_item_id=li.id
            WHERE li.shop_id=? AND i.invoice_date BETWEEN ? AND ?
            GROUP BY li.sku_id,li.sku_code_snapshot,li.sku_name_snapshot
            ORDER BY net_sales DESC LIMIT ?
            """,shopId,Date.valueOf(from),Date.valueOf(to),shopId,Date.valueOf(from),Date.valueOf(to),limit);
    }

    public List<Map<String,Object>> expenseBreakdown(LocalDate from, LocalDate to) {
        UUID shopId = shopScope.requireActiveShopId();
        return jdbc.queryForList("""
            SELECT c.id category_id,c.name category,COALESCE(SUM(e.amount),0) total_amount,COUNT(e.id) expense_count
            FROM expense_categories c LEFT JOIN expenses e ON e.shop_id=c.shop_id AND e.category_id=c.id
              AND e.expense_date BETWEEN ? AND ?
            WHERE c.shop_id=? GROUP BY c.id,c.name ORDER BY total_amount DESC,c.name
            """,Date.valueOf(from),Date.valueOf(to),shopId);
    }

    private BigDecimal scalar(String sql,Object... args) {
        BigDecimal value=jdbc.queryForObject(sql,BigDecimal.class,args);
        return value==null?BigDecimal.ZERO:value;
    }
    private BigDecimal decimal(Object value) { return value==null?BigDecimal.ZERO:new BigDecimal(value.toString()); }
}
