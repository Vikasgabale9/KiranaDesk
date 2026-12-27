package com.kirana.common.exception;

import org.springframework.http.HttpStatus;

/** Raised when an operation conflicts with the current business state. */
public class ConflictException extends ApplicationException {

    public ConflictException(String message) {
        super("CONFLICT", message, HttpStatus.CONFLICT);
    }
}
