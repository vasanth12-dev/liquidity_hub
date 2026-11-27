package com.liquidityhub.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyUtilTest {

    @Test
    void scaledNullBecomesZeroAtScaleFour() {
        assertEquals(new BigDecimal("0.0000"), MoneyUtil.scaled(null));
    }

    @Test
    void scaledRoundsHalfUpToFourDecimals() {
        assertEquals(new BigDecimal("1.2346"), MoneyUtil.scaled(new BigDecimal("1.23455")));
    }

    @Test
    void nullToZeroReturnsZeroForNull() {
        assertEquals(0, MoneyUtil.nullToZero(null).compareTo(BigDecimal.ZERO));
    }

    @Test
    void nullToZeroPreservesValue() {
        BigDecimal value = new BigDecimal("42.50");
        assertEquals(value, MoneyUtil.nullToZero(value));
    }
}
