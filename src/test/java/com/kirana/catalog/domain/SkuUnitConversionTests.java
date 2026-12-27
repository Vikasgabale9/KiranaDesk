package com.kirana.catalog.domain;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class SkuUnitConversionTests {
    @Test
    void conversionFactorMustBePositive() {
        assertThatThrownBy(() -> new SkuUnitConversion(
                UUID.randomUUID(), UUID.randomUUID(), "CARTON",
                BigDecimal.ZERO, false
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void defaultConversionCannotBeDeactivated() {
        SkuUnitConversion conversion = new SkuUnitConversion(
                UUID.randomUUID(), UUID.randomUUID(), "BOTTLE",
                new BigDecimal("1000"), true
        );

        assertThatThrownBy(conversion::deactivate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("default selling unit");
    }

    @Test
    void alternateConversionCanBeDeactivatedWithoutChangingItsFactor() {
        SkuUnitConversion conversion = new SkuUnitConversion(
                UUID.randomUUID(), UUID.randomUUID(), "CARTON",
                new BigDecimal("12000"), false
        );

        conversion.deactivate();

        assertThat(conversion.isActive()).isFalse();
        assertThat(conversion.getToBaseFactor()).isEqualByComparingTo("12000");
    }
}
