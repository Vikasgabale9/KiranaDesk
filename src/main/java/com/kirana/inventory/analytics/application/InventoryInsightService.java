package com.kirana.inventory.analytics.application;

import com.kirana.common.security.KiranaPrincipal;
import com.kirana.common.security.ShopScopeGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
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
public class InventoryInsightService {
    private final JdbcTemplate jdbc;
    private final ShopScopeGuard shopScope;

    public InventoryInsightService(JdbcTemplate jdbc, ShopScopeGuard shopScope) {
        this.jdbc = jdbc;
        this.shopScope = shopScope;
    }

    public List<Map<String, Object>> lowStock() {
        UUID shopId = shopScope.requireActiveShopId();
        return jdbc.queryForList("""
            SELECT s.id sku_id, s.sku_code, s.display_name sku_name,
                   COALESCE(b.quantity_on_hand, 0) quantity_on_hand,
                   r.reorder_level,
                   r.reorder_level - COALESCE(b.quantity_on_hand, 0) shortage_quantity
            FROM inventory_reorder_settings r
            JOIN skus s ON s.shop_id=r.shop_id AND s.id=r.sku_id AND s.status='ACTIVE'
            LEFT JOIN inventory_balances b ON b.shop_id=r.shop_id AND b.sku_id=r.sku_id
            WHERE r.shop_id=? AND r.reorder_level > 0
              AND COALESCE(b.quantity_on_hand,0) <= r.reorder_level
            ORDER BY shortage_quantity DESC, s.display_name
            """, shopId);
    }

    public List<Map<String, Object>> expiryAlerts(int days) {
        validateDays(days, 1, 365, "days");
        UUID shopId = shopScope.requireActiveShopId();
        LocalDate today = LocalDate.now();
        return jdbc.queryForList("""
            SELECT b.id batch_id, s.id sku_id, s.sku_code, s.display_name sku_name,
                   b.batch_number, b.expiry_date, b.remaining_quantity,
                   (b.expiry_date - ?) days_until_expiry,
                   CASE WHEN b.expiry_date < ? THEN 'EXPIRED' ELSE 'EXPIRING_SOON' END alert_type
            FROM inventory_batches b
            JOIN skus s ON s.shop_id=b.shop_id AND s.id=b.sku_id
            WHERE b.shop_id=? AND b.remaining_quantity > 0
              AND b.expiry_date IS NOT NULL AND b.expiry_date <= ?
            ORDER BY b.expiry_date, s.display_name, b.received_date
            """, Date.valueOf(today), Date.valueOf(today), shopId, Date.valueOf(today.plusDays(days)));
    }

    public List<Map<String, Object>> slowMoving(int inactiveDays) {
        validateDays(inactiveDays, 1, 730, "inactiveDays");
        UUID shopId = shopScope.requireActiveShopId();
        LocalDate cutoff = LocalDate.now().minusDays(inactiveDays);
        return jdbc.queryForList("""
            WITH last_sales AS (
                SELECT li.sku_id, MAX(i.invoice_date) last_sold_date,
                       SUM(li.quantity) FILTER (WHERE i.invoice_date >= ?) recent_sold_quantity
                FROM sales_invoice_items li
                JOIN sales_invoices i ON i.shop_id=li.shop_id AND i.id=li.sales_invoice_id
                WHERE li.shop_id=? AND i.status IN ('PAID','PARTIALLY_PAID','CREDIT','RETURNED')
                GROUP BY li.sku_id
            )
            SELECT s.id sku_id, s.sku_code, s.display_name sku_name,
                   COALESCE(b.quantity_on_hand,0) quantity_on_hand,
                   ls.last_sold_date,
                   CASE WHEN ls.last_sold_date IS NULL THEN NULL
                        ELSE (? - ls.last_sold_date) END days_since_last_sale,
                   COALESCE(ls.recent_sold_quantity,0) recent_sold_quantity,
                   CASE WHEN ls.last_sold_date IS NULL THEN 'NEVER_SOLD' ELSE 'SLOW_MOVING' END insight_type
            FROM skus s
            LEFT JOIN inventory_balances b ON b.shop_id=s.shop_id AND b.sku_id=s.id
            LEFT JOIN last_sales ls ON ls.sku_id=s.id
            WHERE s.shop_id=? AND s.status='ACTIVE'
              AND COALESCE(b.quantity_on_hand,0) > 0
              AND (ls.last_sold_date IS NULL OR ls.last_sold_date <= ?)
            ORDER BY COALESCE(b.quantity_on_hand,0) DESC, s.display_name
            """, Date.valueOf(cutoff), shopId, Date.valueOf(LocalDate.now()), shopId, Date.valueOf(cutoff));
    }

    @Transactional
    public Map<String, Object> setReorderLevel(UUID skuId, BigDecimal reorderLevel) {
        if (reorderLevel == null || reorderLevel.signum() < 0) {
            throw new IllegalArgumentException("Reorder level must be zero or greater");
        }
        UUID shopId = shopScope.requireActiveShopId();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof KiranaPrincipal principal)) {
            throw new IllegalStateException("Authenticated user context is required");
        }
        int updated = jdbc.update("""
            INSERT INTO inventory_reorder_settings(shop_id,sku_id,reorder_level,updated_by_user_id)
            SELECT ?,s.id,?,? FROM skus s WHERE s.shop_id=? AND s.id=? AND s.status='ACTIVE'
            ON CONFLICT(shop_id,sku_id) DO UPDATE SET reorder_level=EXCLUDED.reorder_level,
                updated_by_user_id=EXCLUDED.updated_by_user_id, updated_at=now()
            """, shopId, reorderLevel, principal.userId(), shopId, skuId);
        if (updated == 0) throw new IllegalArgumentException("Active SKU was not found in the current shop");
        return jdbc.queryForMap("""
            SELECT s.id sku_id,s.sku_code,s.display_name sku_name,r.reorder_level,r.updated_at
            FROM inventory_reorder_settings r JOIN skus s ON s.shop_id=r.shop_id AND s.id=r.sku_id
            WHERE r.shop_id=? AND r.sku_id=?
            """, shopId, skuId);
    }

    public Map<String, Object> summary(int expiryDays, int inactiveDays) {
        List<Map<String, Object>> low = lowStock();
        List<Map<String, Object>> expiry = expiryAlerts(expiryDays);
        List<Map<String, Object>> slow = slowMoving(inactiveDays);
        long expired = expiry.stream().filter(row -> "EXPIRED".equals(row.get("alert_type"))).count();
        return Map.of("lowStockCount", low.size(), "expiryAlertCount", expiry.size(),
                "expiredBatchCount", expired, "slowMovingSkuCount", slow.size(),
                "expiryWindowDays", expiryDays, "inactiveDays", inactiveDays);
    }

    private void validateDays(int days, int min, int max, String field) {
        if (days < min || days > max) throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
    }
}
