package com.kirana.procurement.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ProcurementRequests {
    private ProcurementRequests() {}

    public record SupplierRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 120) String contactPerson,
            @Pattern(regexp = "^$|[+0-9() -]{7,20}") String phone,
            @Email @Size(max = 254) String email,
            @Size(max = 500) String address,
            @Pattern(regexp = "^$|[0-9A-Z]{15}") String gstin,
            @Size(max = 1000) String notes
    ) {}

    public record PurchaseOrderItemRequest(
            @NotNull UUID skuId,
            @NotBlank @Size(max = 12) @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]*") String unitCode,
            @NotNull @DecimalMin("0.000001") @Digits(integer = 14, fraction = 6) BigDecimal quantity,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal quotedUnitPrice
    ) {}

    public record CreatePurchaseOrderRequest(
            @NotNull UUID supplierId,
            LocalDate expectedDate,
            @Size(max = 1000) String notes,
            @NotEmpty List<@Valid PurchaseOrderItemRequest> items
    ) {}

    public record GoodsReceiptItemRequest(
            @NotNull UUID purchaseOrderItemId,
            @NotNull @DecimalMin("0.0") @Digits(integer = 14, fraction = 6) BigDecimal acceptedQuantity,
            @NotNull @DecimalMin("0.0") @Digits(integer = 14, fraction = 6) BigDecimal rejectedQuantity,
            @Size(max = 300) String rejectionReason
    ) {}

    public record CreateGoodsReceiptRequest(
            @Size(max = 1000) String notes,
            @NotEmpty List<@Valid GoodsReceiptItemRequest> items
    ) {}

    public record PurchaseInvoiceItemRequest(
            @NotNull UUID skuId,
            @NotBlank @Size(max = 12) @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]*") String unitCode,
            @NotNull @DecimalMin("0.000001") @Digits(integer = 14, fraction = 6) BigDecimal quantity,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal unitPrice,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal discountAmount,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") @Digits(integer = 3, fraction = 2) BigDecimal taxRate,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal taxAmount,
            boolean taxRecoverable
    ) {}

    public record CreatePurchaseInvoiceRequest(
            @NotNull UUID supplierId,
            UUID purchaseOrderId,
            @Size(max = 80) String supplierInvoiceNumber,
            @NotNull LocalDate invoiceDate,
            LocalDate dueDate,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal additionalCharges,
            @Size(max = 1000) String notes,
            @NotEmpty List<@Valid PurchaseInvoiceItemRequest> items
    ) {}


    public record PurchaseReturnItemRequest(
            @NotNull UUID purchaseInvoiceItemId,
            @NotNull @DecimalMin("0.000001") @Digits(integer = 14, fraction = 6) BigDecimal quantity
    ) {}

    public record CreatePurchaseReturnRequest(
            @NotNull LocalDate returnDate,
            @NotBlank @Size(max = 20) String reasonCode,
            @Size(max = 500) String reason,
            @NotEmpty List<@Valid PurchaseReturnItemRequest> items
    ) {}

    public record SupplierPaymentAllocationRequest(
            @NotNull UUID purchaseInvoiceId,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 15, fraction = 4) BigDecimal amount
    ) {}

    public record SupplierPaymentRequest(
            @NotNull LocalDate paymentDate,
            @NotBlank String paymentMethod,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 15, fraction = 4) BigDecimal amount,
            @Size(max = 100) String referenceNumber,
            @Size(max = 500) String notes,
            List<@Valid SupplierPaymentAllocationRequest> allocations
    ) {}
}
