package com.kirana.common.response;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiErrorResponseTests {

    @Test
    void errorResponseAlwaysMarksSuccessAsFalse() {
        ApiErrorResponse response = new ApiErrorResponse(
                true,
                "VALIDATION_FAILED",
                "Invalid request.",
                Map.of("name", "Name is required."),
                null,
                "/api/v1/products"
        );

        assertThat(response.success()).isFalse();
        assertThat(response.code()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.details()).containsEntry("name", "Name is required.");
        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    void errorDetailsCannotBeModifiedAfterConstruction() {
        ApiErrorResponse response = new ApiErrorResponse(
                false,
                "VALIDATION_FAILED",
                "Invalid request.",
                Map.of("name", "Name is required."),
                null,
                "/api/v1/products"
        );

        assertThatThrownBy(() -> response.details().put("price", "Invalid price."))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
