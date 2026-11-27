package com.liquidityhub.validator;

import com.liquidityhub.exception.MakerCheckerViolationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MakerCheckerValidatorTest {

    @Test
    void throwsWhenMakerEqualsChecker() {
        assertThrows(MakerCheckerViolationException.class,
                () -> MakerCheckerValidator.validate(1L, 1L));
    }

    @Test
    void passesWhenMakerDiffersFromChecker() {
        assertDoesNotThrow(() -> MakerCheckerValidator.validate(1L, 2L));
    }

    @Test
    void passesWhenMakerIsNull() {
        assertDoesNotThrow(() -> MakerCheckerValidator.validate(null, 2L));
    }
}
