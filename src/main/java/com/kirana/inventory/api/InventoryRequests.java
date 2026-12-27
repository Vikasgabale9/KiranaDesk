package com.kirana.inventory.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class InventoryRequests {
    private InventoryRequests() {}
    public record OpeningStockRequest(@NotNull UUID skuId, @NotNull @DecimalMin(value="0.000001") BigDecimal quantity,
        @NotNull @DecimalMin("0.0") BigDecimal unitCost, LocalDate expiryDate,
        @NotNull LocalDate receivedDate, @Size(max=60) String batchNumber, @NotBlank @Size(max=500) String reason) {}
    public record AdjustmentRequest(@NotNull UUID skuId, @NotNull @DecimalMin(value="0.000001") BigDecimal quantity,
        @NotNull @DecimalMin("0.0") BigDecimal unitCost, @NotNull Boolean increase,
        LocalDate expiryDate, @Size(max=60) String batchNumber, @NotBlank @Size(max=500) String reason) {}
    public record ReceiptPostingRequest(@NotNull UUID goodsReceiptId, @NotNull List<@Valid ReceiptBatch> batches) {}
    public record ReceiptBatch(@NotNull UUID purchaseOrderItemId, @NotNull LocalDate receivedDate,
        LocalDate expiryDate, @Size(max=60) String batchNumber) {}
    public record ReturnPostingRequest(@NotNull UUID purchaseReturnId,
        @NotNull List<@Valid ReturnBatch> items) {}
    public record ReturnBatch(@NotNull UUID purchaseReturnItemId, @NotNull UUID batchId,
        @NotNull @DecimalMin(value="0.000001") BigDecimal quantity) {}
}
