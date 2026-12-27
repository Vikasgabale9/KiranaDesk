package com.kirana.catalog.domain;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class ProductCategoryTests {
    @Test
    void categoryNameIsTrimmedAndCanBeArchived() {
        ProductCategory category = new ProductCategory(
                UUID.randomUUID(), UUID.randomUUID(), "  Grocery  ", " Daily essentials "
        );

        assertThat(category.getName()).isEqualTo("Grocery");
        assertThat(category.getDescription()).isEqualTo("Daily essentials");

        category.archive();

        assertThat(category.getStatus()).isEqualTo(CatalogStatus.ARCHIVED);
    }

    @Test
    void blankCategoryNameIsRejected() {
        assertThatThrownBy(() -> new ProductCategory(
                UUID.randomUUID(), UUID.randomUUID(), " ", null
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
