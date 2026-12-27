package com.kirana.common.exception;

import com.kirana.common.response.ApiErrorResponse;
import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTests {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void applicationExceptionUsesItsStatusAndSafeErrorBody() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/products/unknown");

        ResourceNotFoundException exception = new ResourceNotFoundException("Product");

        ResponseEntity<ApiErrorResponse> response =
                handler.handleApplicationException(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().success()).isFalse();
        assertThat(response.getBody().code()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(response.getBody().path()).isEqualTo("/api/v1/products/unknown");
        assertThat(response.getBody().details()).isEmpty();
    }

    @Test
    void conflictExceptionReturnsConflictStatus() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/products");

        ResponseEntity<ApiErrorResponse> response = handler.handleApplicationException(
                new ConflictException("A product with this SKU already exists."),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("CONFLICT");
    }

    @Test
    void invalidRequestFieldsAreReturnedAsFieldDetails() throws NoSuchMethodException {
        MethodParameter parameter = new MethodParameter(
                getClass().getDeclaredMethod("sampleEndpoint", TestRequest.class),
                0
        );
        BeanPropertyBindingResult bindingResult =
                new BeanPropertyBindingResult(new TestRequest(), "request");
        bindingResult.addError(new FieldError(
                "request",
                "name",
                "",
                false,
                null,
                null,
                "Name is required."
        ));
        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(parameter, bindingResult);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/products");

        ResponseEntity<ApiErrorResponse> response =
                handler.handleMethodArgumentNotValid(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.getBody().details()).containsEntry("name", "Name is required.");
    }


    @Test
    void domainArgumentFailureReturnsBadRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/catalog/skus");

        ResponseEntity<ApiErrorResponse> response =
                handler.handleIllegalArgument(
                        new IllegalArgumentException("Minimum selling price cannot exceed selling price."),
                        request
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_ARGUMENT");
    }

    @Test
    void unexpectedExceptionDoesNotExposeInternalMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/products");

        ResponseEntity<ApiErrorResponse> response = handler.handleUnexpectedException(
                new IllegalStateException("internal-secret-value"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).doesNotContain("internal-secret-value");
        assertThat(response.getBody().code()).isEqualTo("INTERNAL_ERROR");
    }

    @SuppressWarnings("unused")
    private void sampleEndpoint(@Valid TestRequest request) {
    }

    private static class TestRequest {
        private String name;
    }
}
