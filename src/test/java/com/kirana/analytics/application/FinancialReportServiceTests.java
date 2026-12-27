package com.kirana.analytics.application;

import com.kirana.common.security.ShopScopeGuard;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FinancialReportServiceTests {

    @Test
    void profitAndLossAndDashboardReconcileNetSalesCogsExpensesAndCashbook() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ShopScopeGuard scope = mock(ShopScopeGuard.class);
        UUID shopId = UUID.randomUUID();
        when(scope.requireActiveShopId()).thenReturn(shopId);

        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 27);

        // Sales before returns (ex-tax, after discounts) = 12000.00, returns = 525.00, discounts = 150.00, taxCollected = 600.00
        when(jdbc.queryForMap(contains("sales_before_returns"), eq(shopId), any(Date.class), any(Date.class),
                eq(shopId), any(Date.class), any(Date.class)))
                .thenReturn(Map.of(
                        "sales_before_returns", new BigDecimal("12000.00"),
                        "sales_returns", new BigDecimal("525.00"),
                        "discounts", new BigDecimal("150.00"),
                        "tax_collected", new BigDecimal("600.00")
                ));

        // Tax reversed on accepted return = 25.00 (so ex-tax return = 500.00; Net Sales = 12000 - 500 = 11500.00)
        when(jdbc.queryForObject(contains("FROM sales_return_items"), eq(BigDecimal.class),
                eq(shopId), any(Date.class), any(Date.class)))
                .thenReturn(new BigDecimal("25.00"));

        // COGS after return restock = 4500.00 -> Gross Profit = 11500 - 4500 = 7000.00
        when(jdbc.queryForObject(contains("SUM(li.cogs_total)"), eq(BigDecimal.class),
                eq(shopId), any(Date.class), any(Date.class), eq(shopId), any(Date.class), any(Date.class)))
                .thenReturn(new BigDecimal("4500.00"));

        // Operating expenses = 2000.00 -> Net Operating Result = 7000 - 2000 = 5000.00
        when(jdbc.queryForObject(contains("FROM expenses"), eq(BigDecimal.class),
                eq(shopId), any(Date.class), any(Date.class)))
                .thenReturn(new BigDecimal("2000.00"));

        // Cashbook movements (separate from revenue/expenses: e.g. supplier payments & transfers)
        when(jdbc.queryForMap(contains("FROM cashbook_entries"), eq(shopId), any(Date.class), any(Date.class)))
                .thenReturn(Map.of(
                        "cashIn", new BigDecimal("15000.00"),
                        "cashOut", new BigDecimal("25000.00")
                ));
        when(jdbc.queryForObject(contains("SUM(inventory_value)"), eq(BigDecimal.class), eq(shopId)))
                .thenReturn(new BigDecimal("18000.00"));
        when(jdbc.queryForObject(contains("SUM(quantity_on_hand)"), eq(BigDecimal.class), eq(shopId)))
                .thenReturn(new BigDecimal("500.00"));

        FinancialReportService service = new FinancialReportService(jdbc, scope);
        Map<String, Object> dash = service.dashboard(from, to);

        @SuppressWarnings("unchecked")
        Map<String, Object> pnl = (Map<String, Object>) dash.get("profitAndLoss");
        assertThat(pnl.get("netSales")).isEqualTo(new BigDecimal("11500.00"));
        assertThat(pnl.get("costOfGoodsSold")).isEqualTo(new BigDecimal("4500.00"));
        assertThat(pnl.get("grossProfit")).isEqualTo(new BigDecimal("7000.00"));
        assertThat(pnl.get("operatingExpenses")).isEqualTo(new BigDecimal("2000.00"));
        assertThat(pnl.get("netOperatingResult")).isEqualTo(new BigDecimal("5000.00"));
        assertThat(pnl.get("discounts")).isEqualTo(new BigDecimal("150.00"));

        // Cashbook net movement (-10000) does not corrupt Net Operating Result (+5000)
        assertThat(dash.get("netCashMovement")).isEqualTo(new BigDecimal("-10000.00"));
        assertThat(dash.get("inventoryValue")).isEqualTo(new BigDecimal("18000.00"));
    }

    @Test
    void dailyTrendQueriesFormattedIsoDateStringsAndNetSales() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ShopScopeGuard scope = mock(ShopScopeGuard.class);
        UUID shopId = UUID.randomUUID();
        when(scope.requireActiveShopId()).thenReturn(shopId);

        LocalDate from = LocalDate.of(2026, 12, 13);
        LocalDate to = LocalDate.of(2026, 12, 14);

        when(jdbc.queryForList(contains("to_char(d.day_date, 'YYYY-MM-DD') AS day"),
                any(Date.class), any(Date.class),
                eq(shopId), any(Date.class), any(Date.class),
                eq(shopId), any(Date.class), any(Date.class),
                eq(shopId), any(Date.class), any(Date.class)))
                .thenReturn(List.of(
                        Map.of("day", "2026-12-13", "net_sales", new BigDecimal("500.00"), "expenses", BigDecimal.ZERO),
                        Map.of("day", "2026-12-14", "net_sales", new BigDecimal("1200.00"), "expenses", new BigDecimal("300.00"))
                ));

        FinancialReportService service = new FinancialReportService(jdbc, scope);
        List<Map<String, Object>> trend = service.dailyTrend(from, to);

        assertThat(trend).hasSize(2);
        assertThat(trend.get(0).get("day")).isEqualTo("2026-12-13");
        assertThat(trend.get(1).get("day")).isEqualTo("2026-12-14");
    }
}
