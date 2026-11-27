package com.liquidityhub.util;

import com.liquidityhub.constants.AppConstants;
import com.liquidityhub.entity.enums.InterestBasis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Interest computation helpers supporting the ACTUAL/365, ACTUAL/360 and
 * 30/360 day-count conventions. All results are rounded HALF_UP at scale 4.
 */
public final class InterestCalculationUtil {

    private static final BigDecimal PERCENT_DIVISOR = BigDecimal.valueOf(100L);

    private InterestCalculationUtil() {
        // Utility class - prevent instantiation.
    }

    /**
     * Computes the day count between two dates for the given basis.
     */
    public static long dayCount(LocalDate from, LocalDate to, InterestBasis basis) {
        if (basis == InterestBasis.THIRTY_360) {
            return thirty360DayCount(from, to);
        }
        return ChronoUnit.DAYS.between(from, to);
    }

    /**
     * Computes simple interest for the period using
     * {@code principal * rate% * days / (100 * yearDenominator)}.
     */
    public static BigDecimal computeInterest(BigDecimal principal, BigDecimal annualRatePercent,
                                             LocalDate from, LocalDate to, InterestBasis basis) {
        long days = dayCount(from, to, basis);
        int yearDenominator = (basis == InterestBasis.ACTUAL_365)
                ? AppConstants.DAYS_IN_YEAR_365
                : AppConstants.DAYS_IN_YEAR_360;

        BigDecimal divisor = PERCENT_DIVISOR.multiply(BigDecimal.valueOf(yearDenominator));
        return principal
                .multiply(annualRatePercent)
                .multiply(BigDecimal.valueOf(days))
                .divide(divisor, AppConstants.MONETARY_SCALE, RoundingMode.HALF_UP);
    }

    private static long thirty360DayCount(LocalDate from, LocalDate to) {
        int d1 = from.getDayOfMonth();
        int d2 = to.getDayOfMonth();
        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && d1 == 30) {
            d2 = 30;
        }
        return 360L * (to.getYear() - from.getYear())
                + 30L * (to.getMonthValue() - from.getMonthValue())
                + (d2 - d1);
    }
}
