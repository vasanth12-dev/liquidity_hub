package com.liquidityhub.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReferenceGeneratorTest {

    @Test
    void generatesPaymentReferenceWithSixDigitSequence() {
        String reference = ReferenceGenerator.generate("PAY", LocalDate.of(2026, 6, 9), 7, 6);
        assertEquals("PAY-20260609-000007", reference);
    }

    @Test
    void generatesLoanReferenceWithFourDigitSequence() {
        String reference = ReferenceGenerator.generate("ICL", LocalDate.of(2026, 6, 9), 12, 4);
        assertEquals("ICL-20260609-0012", reference);
    }
}
