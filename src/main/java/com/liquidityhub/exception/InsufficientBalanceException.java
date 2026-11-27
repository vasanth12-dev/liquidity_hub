package com.liquidityhub.exception;

/**
 * Thrown when an operation would overdraw an account or position beyond the
 * permitted limit. Maps to HTTP 422.
 */
public class InsufficientBalanceException extends LiquidityHubException {

    public InsufficientBalanceException(String message) {
        super(message);
    }
}
