package com.kirana.customer.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class CustomerResponses {
    private CustomerResponses() {}
    public record CustomerView(UUID id,String name,String phone,String email,String address,
        String notes,BigDecimal creditLimit,String status,BigDecimal outstanding,BigDecimal availableCredit,
        Instant createdAt,Instant updatedAt) {}
    public record ChargeView(UUID id,String chargeNumber,LocalDate chargeDate,String description,
        String referenceType,UUID referenceId,BigDecimal amount,BigDecimal paidAmount,BigDecimal outstanding) {}
    public record PaymentView(UUID id,String receiptNumber,LocalDate paymentDate,String paymentMethod,
        BigDecimal amount,BigDecimal allocatedAmount,BigDecimal unallocatedCredit,String referenceNumber) {}
    public record LedgerEntry(UUID id,String entryType,BigDecimal debitAmount,BigDecimal creditAmount,
        String referenceType,UUID referenceId,String description,Instant createdAt,BigDecimal runningBalance) {}
    public record CustomerBalance(UUID customerId,BigDecimal totalCharges,BigDecimal totalPayments,
        BigDecimal outstanding,BigDecimal unallocatedCredit) {}
}
