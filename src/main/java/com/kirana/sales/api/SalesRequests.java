package com.kirana.sales.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class SalesRequests {
    private SalesRequests() {}
    public record CreateSaleRequest(@NotNull LocalDate invoiceDate,UUID customerId,
        @NotBlank @Size(max=100) String idempotencyKey,@Size(max=500) String notes,
        @NotNull @DecimalMin("0.0") @Digits(integer=15,fraction=4) BigDecimal paidAmount,
        @NotBlank @Size(max=20) String paymentMethod,@Size(max=100) String paymentReference,
        @NotEmpty List<@Valid SaleItemRequest> items) {}
    public record SaleItemRequest(@NotNull UUID skuId,@NotBlank @Size(max=12) String unitCode,
        @NotNull @DecimalMin(value="0.000001") @Digits(integer=14,fraction=6) BigDecimal quantity,
        @NotNull @DecimalMin("0.0") @Digits(integer=15,fraction=4) BigDecimal discountAmount) {}
    public record CreateReturnRequest(@NotNull LocalDate returnDate,@NotBlank @Size(max=24) String reasonCode,
        @Size(max=500) String reason,@NotEmpty List<@Valid ReturnItemRequest> items) {}
    public record ReturnItemRequest(@NotNull UUID salesInvoiceItemId,
        @NotNull @DecimalMin(value="0.000001") @Digits(integer=14,fraction=6) BigDecimal quantity,
        @NotNull @DecimalMin("0.0") @Digits(integer=14,fraction=6) BigDecimal acceptedQuantity,
        @NotNull @DecimalMin("0.0") @Digits(integer=14,fraction=6) BigDecimal rejectedQuantity) {}
}
