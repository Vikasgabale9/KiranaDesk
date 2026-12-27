package com.kirana.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class InventoryResponses {
    private InventoryResponses() {}
    public record Balance(UUID skuId, String skuCode, String skuName, String baseUnit,
        BigDecimal quantityOnHand, BigDecimal inventoryValue, BigDecimal averageUnitCost) {}
    public record Batch(UUID id, UUID skuId, String batchNumber, LocalDate expiryDate,
        LocalDate receivedDate, BigDecimal remainingQuantity) {}
    public record Movement(UUID id, UUID skuId, String skuCode, String movementType,
        String direction, BigDecimal quantity, BigDecimal unitCost, BigDecimal totalCost,
        String referenceType, UUID referenceId, String reason, Instant createdAt) {}
    public record Reconciliation(UUID skuId, BigDecimal balanceQuantity,
        BigDecimal batchQuantity, BigDecimal costLayerQuantity, boolean quantityMatches) {}
}
