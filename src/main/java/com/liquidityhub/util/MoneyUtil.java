package com.liquidityhub.util;

import com.liquidityhub.constants.AppConstants;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Centralises monetary {@link BigDecimal} handling so every amount is stored
 * and computed at a consistent scale ({@code DECIMAL(19,4)}) with HALF_UP
 * rounding.
 */
public final class MoneyUtil {

    private MoneyUtil() {
        // Utility class - prevent instantiation.
    }

    public static BigDecimal scaled(BigDecimal value) {
        BigDecimal source = value != null ? value : BigDecimal.ZERO;
        return source.setScale(AppConstants.MONETARY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
