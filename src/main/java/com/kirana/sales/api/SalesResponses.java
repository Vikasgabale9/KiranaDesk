package com.kirana.sales.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class SalesResponses {
    private SalesResponses() {}
    public record SaleItem(UUID id,UUID skuId,String skuCode,String skuName,String unitCode,
        BigDecimal quantity,BigDecimal baseQuantity,BigDecimal unitPrice,BigDecimal discountAmount,
        BigDecimal taxRate,BigDecimal taxAmount,BigDecimal lineTotal,BigDecimal cogsTotal) {}
    public record Payment(UUID id,String paymentNumber,LocalDate paymentDate,String paymentMethod,
        BigDecimal amount,String referenceNumber) {}
    public record Invoice(UUID id,String invoiceNumber,String financialYear,UUID customerId,
        LocalDate invoiceDate,BigDecimal subtotal,BigDecimal discountTotal,BigDecimal taxTotal,
        BigDecimal totalAmount,BigDecimal paidAmount,BigDecimal dueAmount,String status,
        List<SaleItem> items,List<Payment> payments,Instant createdAt) {}
    public record ReturnItem(UUID id,UUID salesInvoiceItemId,BigDecimal quantity,
        BigDecimal acceptedQuantity,BigDecimal rejectedQuantity,BigDecimal creditAmount) {}
    public record SalesReturn(UUID id,String returnNumber,UUID salesInvoiceId,LocalDate returnDate,
        String reasonCode,String reason,BigDecimal creditAmount,List<ReturnItem> items) {}
}
