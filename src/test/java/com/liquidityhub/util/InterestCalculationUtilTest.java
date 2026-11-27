package com.liquidityhub.util;

import com.liquidityhub.entity.enums.InterestBasis;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InterestCalculationUtilTest {

    private static final BigDecimal PRINCIPAL = new BigDecimal("1000000.0000");
    private static final BigDecimal RATE = new BigDecimal("5.0000");
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 2, 1);

    @Test
    @DisplayName("ACTUAL/365 uses the real day count and a 365 denominator")
    void actual365Interest() {
        BigDecimal interest = InterestCalculationUtil.computeInterest(
                PRINCIPAL, RATE, START, END, InterestBasis.ACTUAL_365);
        assertEquals(0, interest.compareTo(new BigDecimal("4246.5753")));
    }

    @Test
    @DisplayName("ACTUAL/360 uses the real day count and a 360 denominator")
    void actual360Interest() {
        BigDecimal interest = InterestCalculationUtil.computeInterest(
                PRINCIPAL, RATE, START, END, InterestBasis.ACTUAL_360);
        assertEquals(0, interest.compareTo(new BigDecimal("4305.5556")));
    }

    @Test
    @DisplayName("30/360 uses a 30-day month and a 360 denominator")
    void thirty360Interest() {
        BigDecimal interest = InterestCalculationUtil.computeInterest(
                PRINCIPAL, RATE, START, END, InterestBasis.THIRTY_360);
        assertEquals(0, interest.compareTo(new BigDecimal("4166.6667")));
    }

    @Test
    @DisplayName("ACTUAL day count is the calendar difference")
    void actualDayCount() {
        assertEquals(31, InterestCalculationUtil.dayCount(START, END, InterestBasis.ACTUAL_365));
    }

    @Test
    @DisplayName("30/360 applies the end-of-month 31->30 adjustment")
    void thirty360DayCount() {
        long days = InterestCalculationUtil.dayCount(
                LocalDate.of(2026, 1, 31), LocalDate.of(2026, 3, 31), InterestBasis.THIRTY_360);
        assertEquals(60, days);
    }
}
