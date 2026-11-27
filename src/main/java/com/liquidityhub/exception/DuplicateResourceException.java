package com.liquidityhub.exception;

/**
 * Thrown when creating a resource that violates a uniqueness constraint.
 * Maps to HTTP 409.
 */
public class DuplicateResourceException extends LiquidityHubException {

    public DuplicateResourceException(String message) {
        super(message);
    }

    public DuplicateResourceException(String resource, String field, Object value) {
        super(String.format("%s already exists with %s: '%s'", resource, field, value));
    }
}
