package com.kirana.common.response;

import java.time.Instant;

/** Standard successful API response envelope. */
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        Instant timestamp,
        String path
) {
    public ApiResponse {
        timestamp = timestamp == null ? Instant.now() : timestamp;
        path = path == null ? "" : path;
    }

    public static <T> ApiResponse<T> success(String message, T data, String path) {
        return new ApiResponse<>(true, message, data, Instant.now(), path);
    }

    public static ApiResponse<Void> success(String message, String path) {
        return new ApiResponse<>(true, message, null, Instant.now(), path);
    }
}
