package com.kirana.common.response;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTests {

    @Test
    void successResponseContainsExpectedValues() {
        ApiResponse<String> response = ApiResponse.success(
                "Product created successfully.",
                "SKU-001",
                "/api/v1/products"
        );

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Product created successfully.");
        assertThat(response.data()).isEqualTo("SKU-001");
        assertThat(response.timestamp()).isNotNull();
        assertThat(response.path()).isEqualTo("/api/v1/products");
    }

    @Test
    void successResponseWithoutDataIsSupported() {
        ApiResponse<Void> response = ApiResponse.success(
                "Operation completed successfully.",
                "/api/v1/example"
        );

        assertThat(response.success()).isTrue();
        assertThat(response.data()).isNull();
        assertThat(response.timestamp()).isNotNull();
    }
}
