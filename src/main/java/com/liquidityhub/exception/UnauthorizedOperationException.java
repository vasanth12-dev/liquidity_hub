package com.liquidityhub.exception;

/**
 * Thrown when an authenticated user attempts an operation they are not
 * permitted to perform. Maps to HTTP 403.
 */
public class UnauthorizedOperationException extends LiquidityHubException {

    public UnauthorizedOperationException(String message) {
        super(message);
    }
}
