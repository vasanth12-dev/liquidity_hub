package com.liquidityhub.validator;

import com.liquidityhub.exception.MakerCheckerViolationException;

/**
 * Enforces the maker-checker control: the user who creates a record must not be
 * the user who approves it.
 */
public final class MakerCheckerValidator {

    private MakerCheckerValidator() {
        // Utility class - prevent instantiation.
    }

    public static void validate(Long makerUserId, Long checkerUserId) {
        if (makerUserId != null && makerUserId.equals(checkerUserId)) {
            throw new MakerCheckerViolationException();
        }
    }
}
