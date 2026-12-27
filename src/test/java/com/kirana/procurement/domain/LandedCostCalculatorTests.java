package com.kirana.procurement.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LandedCostCalculatorTests {

    @Test
    void recoverableTaxIsExcludedFromLandedCost() {
        BigDecimal landed = LandedCostCalculator.calculateTotal(
                new BigDecimal("100.00"),
                new BigDecimal("10.00"),
                new BigDecimal("5.00"),
                new BigDecimal("18.00"),
                true
        );

        assertThat(landed).isEqualByComparingTo("95.0000");
    }

    @Test
    void nonRecoverableTaxIsIncludedInLandedCost() {
        BigDecimal landed = LandedCostCalculator.calculateTotal(
                new BigDecimal("100.00"),
                new BigDecimal("10.00"),
                new BigDecimal("5.00"),
                new BigDecimal("18.00"),
                false
        );

        assertThat(landed).isEqualByComparingTo("113.0000");
    }

    @Test
    void landedCostPerBaseUnitUsesExactDecimalDivision() {
        BigDecimal perUnit = LandedCostCalculator.perBaseUnit(
                new BigDecimal("60.0000"),
                new BigDecimal("6000.000000")
        );

        assertThat(perUnit).isEqualByComparingTo("0.01000000");
    }

    @Test
    void discountCannotExceedGrossAmount() {
        assertThatThrownBy(() -> LandedCostCalculator.calculateTotal(
                new BigDecimal("10"), new BigDecimal("11"),
                BigDecimal.ZERO, BigDecimal.ZERO, true
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void baseQuantityMustBePositive() {
        assertThatThrownBy(() -> LandedCostCalculator.perBaseUnit(
                new BigDecimal("10"), BigDecimal.ZERO
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
