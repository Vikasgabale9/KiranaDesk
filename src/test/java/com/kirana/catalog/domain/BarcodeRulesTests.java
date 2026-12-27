package com.kirana.catalog.domain;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class BarcodeRulesTests {
    @Test
    void acceptsValidEan13CheckDigit() {
        assertThat(BarcodeRules.normalizeAndValidate("8901234567890", BarcodeType.EAN_13))
                .isEqualTo("8901234567890");
    }

    @Test
    void rejectsInvalidEan13CheckDigit() {
        assertThatThrownBy(() ->
                BarcodeRules.normalizeAndValidate("8901234567891", BarcodeType.EAN_13))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("check digit");
    }

    @Test
    void requiresTwelveDigitsForUpcA() {
        assertThatThrownBy(() ->
                BarcodeRules.normalizeAndValidate("12345", BarcodeType.UPC_A))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exactly 12 digits");
    }
}
