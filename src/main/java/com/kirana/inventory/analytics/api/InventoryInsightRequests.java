package com.kirana.inventory.analytics.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public final class InventoryInsightRequests {
    private InventoryInsightRequests() {}

    public record ReorderLevelRequest(@NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal reorderLevel) {}
}
