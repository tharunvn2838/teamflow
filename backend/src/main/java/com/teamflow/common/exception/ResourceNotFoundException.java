package com.teamflow.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a requested domain resource cannot be found or accessed.
 */
public class ResourceNotFoundException extends BusinessException {

    public ResourceNotFoundException(String message) {
        super(message, HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }
}
