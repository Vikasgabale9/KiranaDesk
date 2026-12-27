package com.kirana.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Objects;

/** Base exception for expected application failures. */
public class ApplicationException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public ApplicationException(String code, String message, HttpStatus status) {
        super(message);
        this.code = Objects.requireNonNull(code, "code must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
