package com.liquidityhub.exception;

/**
 * Thrown when a domain invariant or business rule is violated. Maps to HTTP 422.
 */
public class BusinessRuleViolationException extends LiquidityHubException {

    public BusinessRuleViolationException(String message) {
        super(message);
    }
}
