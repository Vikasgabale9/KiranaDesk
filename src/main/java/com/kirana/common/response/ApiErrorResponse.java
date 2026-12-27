package com.kirana.common.response;

import java.time.Instant;
import java.util.Map;

/** Standard error response envelope. */
public record ApiErrorResponse(
        boolean success,
        String code,
        String message,
        Map<String, String> details,
        Instant timestamp,
        String path
) {
    public ApiErrorResponse {
        success = false;
        details = details == null ? Map.of() : Map.copyOf(details);
        timestamp = timestamp == null ? Instant.now() : timestamp;
        path = path == null ? "" : path;
    }
}
