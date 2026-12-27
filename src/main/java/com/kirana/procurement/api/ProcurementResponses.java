package com.kirana.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProcurementResponses {
    private ProcurementResponses() {}

    public record SupplierView(
            UUID id, String name, String contactPerson, String phone, String email,
            String address, String gstin, String notes, String status,
            Instant createdAt, Instant updatedAt
    ) {}

    public record PurchaseOrderItemView(
            UUID id, UUID skuId, String skuCode, String skuName,
            String unitCode, BigDecimal conversionToBase,
            BigDecimal orderedQuantity, BigDecimal acceptedQuantity,
            BigDecimal rejectedQuantity, BigDecimal remainingQuantity,
            BigDecimal quotedUnitPrice
    ) {}

    public record PurchaseOrderView(
            UUID id, String orderNumber, UUID supplierId, String supplierName,
            String status, Instant orderedAt, LocalDate expectedDate,
            String notes, List<PurchaseOrderItemView> items
    ) {}

    public record GoodsReceiptItemView(
            UUID id, UUID purchaseOrderItemId, BigDecimal acceptedQuantity,
            BigDecimal rejectedQuantity, String rejectionReason
    ) {}

    public record GoodsReceiptView(
            UUID id, String receiptNumber, UUID purchaseOrderId,
            Instant receivedAt, String notes, String postingStatus, int postingAttempts,
            String postingFailureReason, Instant postedAt, List<GoodsReceiptItemView> items
    ) {}

    public record PurchaseInvoiceItemView(
            UUID id, UUID skuId, UUID purchaseOrderItemId, String skuCode, String skuName,
            String unitCode, BigDecimal quantity, BigDecimal baseQuantity,
            BigDecimal unitPrice, BigDecimal grossAmount, BigDecimal discountAmount,
            BigDecimal taxRate, BigDecimal taxAmount, boolean taxRecoverable,
            BigDecimal allocatedAdditionalCharge, BigDecimal landedCostTotal,
            BigDecimal landedCostPerBaseUnit
    ) {}

    public record PurchaseInvoiceView(
            UUID id, UUID supplierId, String supplierName, UUID purchaseOrderId,
            String supplierInvoiceNumber, LocalDate invoiceDate, LocalDate dueDate,
            BigDecimal subtotal, BigDecimal discountTotal, BigDecimal additionalCharges,
            BigDecimal taxTotal, BigDecimal totalAmount, BigDecimal paidAmount,
            BigDecimal outstandingAmount, String status, List<PurchaseInvoiceItemView> items
    ) {}

    public record SupplierPaymentView(
            UUID id, String paymentNumber, UUID supplierId, LocalDate paymentDate,
            String paymentMethod, BigDecimal amount, BigDecimal allocatedAmount,
            BigDecimal unallocatedAdvance, String referenceNumber
    ) {}

    public record SupplierBalanceView(
            UUID supplierId, String supplierName, BigDecimal invoicedAmount,
            BigDecimal allocatedPayments, BigDecimal outstandingPayable,
            BigDecimal unallocatedAdvances, BigDecimal supplierCreditBalance
    ) {}

    public record PurchaseReturnItemView(
            UUID id, UUID purchaseInvoiceItemId, BigDecimal quantity,
            String unitCode, BigDecimal baseQuantity, BigDecimal creditAmount
    ) {}

    public record PurchaseReturnView(
            UUID id, String returnNumber, UUID supplierId, UUID purchaseInvoiceId,
            LocalDate returnDate, String reasonCode, String reason,
            BigDecimal creditAmount, String postingStatus, int postingAttempts,
            String postingFailureReason, Instant postedAt, List<PurchaseReturnItemView> items
    ) {}

    public record SupplierPriceComparisonView(
            UUID supplierId, String supplierName, UUID skuId,
            String skuCode, String skuName, String baseUnitCode,
            BigDecimal landedCostPerBaseUnit, LocalDate invoiceDate,
            String supplierInvoiceNumber
    ) {}
}
