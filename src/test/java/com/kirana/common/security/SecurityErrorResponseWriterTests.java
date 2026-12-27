package com.kirana.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityErrorResponseWriterTests {

    @Test
    void writesConsistentJsonErrorAndEscapesRequestPath() throws Exception {
        SecurityErrorResponseWriter writer = new SecurityErrorResponseWriter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/items/\"quoted\"");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(request, response, HttpStatus.UNAUTHORIZED,
                "UNAUTHENTICATED", "Authentication is required.");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(MediaType.parseMediaType(response.getContentType()).isCompatibleWith(MediaType.APPLICATION_JSON)).isTrue();
        assertThat(response.getContentAsString()).contains("\"success\":false");
        assertThat(response.getContentAsString()).contains("\\\"quoted\\\"");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    }
}
