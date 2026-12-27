package com.kirana.finance.api;
import java.math.BigDecimal; import java.time.LocalDate; import java.util.UUID;
public final class CashbookResponses {private CashbookResponses(){} public record Account(UUID id,String code,String name,String type,BigDecimal balance){} public record Entry(UUID id,UUID accountId,LocalDate date,String direction,BigDecimal amount,String sourceType,UUID sourceId,String description,UUID transferGroupId){} }
