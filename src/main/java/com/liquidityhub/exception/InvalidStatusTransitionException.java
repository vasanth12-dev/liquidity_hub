package com.liquidityhub.exception;

/**
 * Thrown when a state machine transition is not permitted from the current
 * status. Maps to HTTP 422.
 */
public class InvalidStatusTransitionException extends LiquidityHubException {

    public InvalidStatusTransitionException(String message) {
        super(message);
    }

    public InvalidStatusTransitionException(String entity, String from, String to) {
        super(String.format("%s cannot transition from %s to %s", entity, from, to));
    }
}
