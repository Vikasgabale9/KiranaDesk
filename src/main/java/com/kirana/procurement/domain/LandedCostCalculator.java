package com.kirana.procurement.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Calculates inventory acquisition cost without including recoverable tax. */
public final class LandedCostCalculator {
    private LandedCostCalculator() {}

    public static BigDecimal calculateTotal(
            BigDecimal grossAmount,
            BigDecimal discountAmount,
            BigDecimal allocatedAdditionalCharges,
            BigDecimal taxAmount,
            boolean taxRecoverable
    ) {
        requireNonNegative(grossAmount, "Gross amount");
        requireNonNegative(discountAmount, "Discount amount");
        requireNonNegative(allocatedAdditionalCharges, "Additional charges");
        requireNonNegative(taxAmount, "Tax amount");
        if (discountAmount.compareTo(grossAmount) > 0) {
            throw new IllegalArgumentException("Discount cannot exceed gross amount.");
        }
        BigDecimal nonRecoverableTax = taxRecoverable ? BigDecimal.ZERO : taxAmount;
        return grossAmount.subtract(discountAmount)
                .add(allocatedAdditionalCharges)
                .add(nonRecoverableTax)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public static BigDecimal perBaseUnit(BigDecimal landedCostTotal, BigDecimal baseQuantity) {
        requireNonNegative(landedCostTotal, "Landed cost");
        if (baseQuantity == null || baseQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Base quantity must be greater than zero.");
        }
        return landedCostTotal.divide(baseQuantity, 8, RoundingMode.HALF_UP);
    }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " cannot be negative or null.");
        }
    }
}
