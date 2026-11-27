package com.liquidityhub.constants;

/**
 * Canonical audit action identifiers. Modelled as String constants (not an
 * enum) so the audit log remains forward-compatible with new action types
 * without requiring schema or enum migrations.
 */
public final class AuditAction {

    private AuditAction() {
        // Utility class - prevent instantiation.
    }

    /* ---- User / Auth ---- */
    public static final String USER_LOGIN = "USER_LOGIN";
    public static final String USER_LOGOUT = "USER_LOGOUT";
    public static final String USER_CREATED = "USER_CREATED";
    public static final String USER_UPDATED = "USER_UPDATED";
    public static final String USER_LOCKED = "USER_LOCKED";
    public static final String USER_ACTIVATED = "USER_ACTIVATED";
    public static final String USER_DEACTIVATED = "USER_DEACTIVATED";

    /* ---- Entity ---- */
    public static final String ENTITY_CREATED = "ENTITY_CREATED";
    public static final String ENTITY_UPDATED = "ENTITY_UPDATED";
    public static final String ENTITY_STATUS_CHANGED = "ENTITY_STATUS_CHANGED";

    /* ---- Account ---- */
    public static final String ACCOUNT_CREATED = "ACCOUNT_CREATED";
    public static final String ACCOUNT_UPDATED = "ACCOUNT_UPDATED";
    public static final String ACCOUNT_FROZEN = "ACCOUNT_FROZEN";
    public static final String ACCOUNT_CLOSED = "ACCOUNT_CLOSED";
    public static final String SIGNATORY_ADDED = "SIGNATORY_ADDED";
    public static final String SIGNATORY_REVOKED = "SIGNATORY_REVOKED";

    /* ---- Positions / Reports ---- */
    public static final String POSITION_CREATED = "POSITION_CREATED";
    public static final String POSITION_CONFIRMED = "POSITION_CONFIRMED";
    public static final String REPORT_GENERATED = "REPORT_GENERATED";
    public static final String REPORT_FINALISED = "REPORT_FINALISED";

    /* ---- Pools ---- */
    public static final String POOL_CREATED = "POOL_CREATED";
    public static final String POOL_UPDATED = "POOL_UPDATED";
    public static final String MEMBER_ADDED = "MEMBER_ADDED";
    public static final String MEMBER_REMOVED = "MEMBER_REMOVED";
    public static final String SWEEP_EXECUTED = "SWEEP_EXECUTED";

    /* ---- Placements ---- */
    public static final String PLACEMENT_CREATED = "PLACEMENT_CREATED";
    public static final String PLACEMENT_APPROVED = "PLACEMENT_APPROVED";
    public static final String PLACEMENT_WITHDRAWN = "PLACEMENT_WITHDRAWN";
    public static final String PLACEMENT_MATURED = "PLACEMENT_MATURED";
    public static final String ROLLOVER_CREATED = "ROLLOVER_CREATED";
    public static final String ROLLOVER_APPROVED = "ROLLOVER_APPROVED";

    /* ---- Payments ---- */
    public static final String PAYMENT_CREATED = "PAYMENT_CREATED";
    public static final String PAYMENT_APPROVED = "PAYMENT_APPROVED";
    public static final String PAYMENT_EXECUTED = "PAYMENT_EXECUTED";
    public static final String PAYMENT_REJECTED = "PAYMENT_REJECTED";
    public static final String PAYMENT_CANCELLED = "PAYMENT_CANCELLED";

    /* ---- IC Loans ---- */
    public static final String LOAN_CREATED = "LOAN_CREATED";
    public static final String LOAN_APPROVED = "LOAN_APPROVED";
    public static final String LOAN_REPAYMENT = "LOAN_REPAYMENT";
    public static final String INTEREST_ACCRUED = "INTEREST_ACCRUED";
    public static final String INTEREST_SETTLED = "INTEREST_SETTLED";

    /* ---- Notifications ---- */
    public static final String NOTIFICATION_CREATED = "NOTIFICATION_CREATED";
}
