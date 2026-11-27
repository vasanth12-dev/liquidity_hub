package com.liquidityhub.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Generates human-readable, sortable business references of the form
 * {@code PREFIX-yyyyMMdd-NNNN} (zero-padded sequence). Used for payment
 * instructions, intercompany loans and treasury reports.
 */
public final class ReferenceGenerator {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private ReferenceGenerator() {
        // Utility class - prevent instantiation.
    }

    public static String generate(String prefix, LocalDate date, long sequence, int width) {
        return prefix + "-" + date.format(DATE_FORMAT) + "-"
                + String.format("%0" + width + "d", sequence);
    }
}
