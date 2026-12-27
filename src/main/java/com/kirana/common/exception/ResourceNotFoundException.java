package com.kirana.common.exception;

import org.springframework.http.HttpStatus;

/** Raised when a requested business resource does not exist. */
public class ResourceNotFoundException extends ApplicationException {

    public ResourceNotFoundException(String resourceName) {
        super(
                "RESOURCE_NOT_FOUND",
                resourceName + " was not found.",
                HttpStatus.NOT_FOUND
        );
    }
}
