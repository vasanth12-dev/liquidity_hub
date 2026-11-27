package com.liquidityhub.entity.enums;

/**
 * Lifecycle status of an intercompany loan.
 */
public enum LoanStatus {
    PENDING_APPROVAL,
    ACTIVE,
    PARTIALLY_REPAID,
    REPAID,
    DEFAULTED,
    CANCELLED
}
