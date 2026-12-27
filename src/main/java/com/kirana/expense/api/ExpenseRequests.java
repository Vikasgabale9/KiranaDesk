package com.kirana.expense.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class ExpenseRequests {
 private ExpenseRequests() {}
 public record CategoryRequest(@NotBlank @Size(max=100) String name,@Size(max=300) String description) {}
 public record ExpenseRequest(@NotNull UUID categoryId,@NotNull LocalDate expenseDate,@NotBlank @Size(max=300) String description,
  @Size(max=160) String payee,@NotNull @DecimalMin(value="0.01") BigDecimal amount,LocalDate dueDate,@Size(max=500) String notes) {}
 public record PaymentRequest(@NotNull LocalDate paymentDate,@NotBlank String paymentMethod,@NotNull @DecimalMin(value="0.01") BigDecimal amount,
  @Size(max=100) String referenceNumber,@Size(max=500) String notes) {}
}
