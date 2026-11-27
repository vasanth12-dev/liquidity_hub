package com.liquidityhub.exception;

/**
 * Thrown when a requested resource cannot be located. Maps to HTTP 404.
 */
public class ResourceNotFoundException extends LiquidityHubException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String resource, String field, Object value) {
        super(String.format("%s not found with %s: '%s'", resource, field, value));
    }
}
