package com.liquidityhub.exception;

/**
 * Thrown when the maker-checker control is breached, i.e. the user creating a
 * record attempts to also approve it. Maps to HTTP 422.
 */
public class MakerCheckerViolationException extends LiquidityHubException {

    public MakerCheckerViolationException() {
        super("Creator and approver must be different users");
    }

    public MakerCheckerViolationException(String message) {
        super(message);
    }
}
