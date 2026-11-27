package com.liquidityhub.exception;

/**
 * Thrown when an operation is attempted against a frozen or closed account.
 * Maps to HTTP 422.
 */
public class AccountFrozenException extends LiquidityHubException {

    public AccountFrozenException(String message) {
        super(message);
    }
}
