package com.liquidityhub.exception;

/**
 * Base type for all business / domain exceptions raised by the platform.
 * Defaults to HTTP 422 (Unprocessable Entity) unless a subclass maps to a
 * more specific status in the {@code GlobalExceptionHandler}.
 */
public class LiquidityHubException extends RuntimeException {

    public LiquidityHubException(String message) {
        super(message);
    }

    public LiquidityHubException(String message, Throwable cause) {
        super(message, cause);
    }
}
