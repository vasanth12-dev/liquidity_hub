package com.liquidityhub.constants;

/**
 * Application-wide constant values. Centralised to avoid magic numbers and
 * magic strings scattered across the codebase (SonarQube compliance).
 */
public final class AppConstants {

    private AppConstants() {
        // Utility class - prevent instantiation.
    }

    /* ---- Security / JWT ---- */
    public static final String AUTH_HEADER = "Authorization";
    public static final String TOKEN_PREFIX = "Bearer ";
    public static final String ROLE_PREFIX = "ROLE_";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_USER_ID = "userId";

    /* ---- Audit outcomes ---- */
    public static final String OUTCOME_SUCCESS = "SUCCESS";
    public static final String OUTCOME_FAILURE = "FAILURE";

    /* ---- Pagination ---- */
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;

    /* ---- BigDecimal scale for monetary / rate calculations ---- */
    public static final int MONETARY_SCALE = 4;
    public static final int DAYS_IN_YEAR_365 = 365;
    public static final int DAYS_IN_YEAR_360 = 360;
}
