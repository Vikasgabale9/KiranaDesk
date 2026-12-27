package com.kirana.customer.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class CustomerRequests {
    private CustomerRequests() {}
    public record CustomerRequest(@NotBlank @Size(max=160) String name,
        @Pattern(regexp="^$|[+0-9() -]{7,20}") String phone,
        @Email @Size(max=254) String email,@Size(max=500) String address,
        @Size(max=1000) String notes,@DecimalMin("0.0") @Digits(integer=15,fraction=4) BigDecimal creditLimit) {}
    public record ChargeRequest(@NotNull LocalDate chargeDate,@NotBlank @Size(max=300) String description,
        @NotNull @DecimalMin(value="0.0001") @Digits(integer=15,fraction=4) BigDecimal amount,
        @Size(max=24) String referenceType,UUID referenceId) {}
    public record AllocationRequest(@NotNull UUID chargeId,
        @NotNull @DecimalMin(value="0.0001") @Digits(integer=15,fraction=4) BigDecimal amount) {}
    public record PaymentRequest(@NotNull LocalDate paymentDate,@NotBlank @Size(max=20) String paymentMethod,
        @NotNull @DecimalMin(value="0.0001") @Digits(integer=15,fraction=4) BigDecimal amount,
        @Size(max=100) String referenceNumber,@Size(max=500) String notes,
        @NotNull List<@Valid AllocationRequest> allocations) {}
}
