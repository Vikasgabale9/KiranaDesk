package com.kirana.catalog.domain;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class SkuTests {
    @Test
    void rejectsMinimumSellingPriceAboveSellingPrice() {
        Sku sku = new Sku(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "OIL-1L", "Cooking oil 1 litre", "ML", "BOTTLE",
                new BigDecimal("110.00"), new BigDecimal("150.00"),
                new BigDecimal("140.00"), "151219", new BigDecimal("5.00"), true
        );

        assertThatThrownBy(() -> sku.updatePrices(
                new BigDecimal("110.00"),
                new BigDecimal("130.00"),
                new BigDecimal("140.00")
        )).isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("Minimum selling price");
    }

    @Test
    void acceptsNullOptionalPurchasePriceAndTaxClassification() {
        Sku sku = new Sku(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "RICE-1KG", "Rice 1 kg", "G", "PACK",
                null, new BigDecimal("80.00"), null,
                null, BigDecimal.ZERO, false
        );

        assertThat(sku.getPurchasePrice()).isNull();
        assertThat(sku.getSellingPrice()).isEqualByComparingTo("80.00");
        assertThat(sku.getGstRate()).isEqualByComparingTo("0");
    }

    @Test
    void rejectsInvalidHsnCode() {
        assertThatThrownBy(() -> new Sku(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "BAD-HSN", "Invalid HSN item", "PCS", "PCS",
                null, BigDecimal.TEN, null, "12AB",
                BigDecimal.ZERO, true
        )).isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("HSN");
    }
}
