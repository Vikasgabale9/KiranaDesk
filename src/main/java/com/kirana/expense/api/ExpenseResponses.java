package com.kirana.expense.api;
import java.math.BigDecimal; import java.time.LocalDate; import java.util.UUID;
public final class ExpenseResponses {
 private ExpenseResponses() {}
 public record Category(UUID id,String name,String description,String status) {}
 public record Expense(UUID id,String expenseNumber,UUID categoryId,String categoryName,LocalDate expenseDate,String description,
  String payee,BigDecimal amount,BigDecimal paidAmount,BigDecimal dueAmount,LocalDate dueDate,String status,String notes) {}
 public record Payment(UUID id,String paymentNumber,LocalDate paymentDate,String paymentMethod,BigDecimal amount,String referenceNumber) {}
}
