package com.liquidityhub.dto.response;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiResponseTest {

    @Test
    void successWrapsDataWithTimestamp() {
        ApiResponse<String> response = ApiResponse.success("payload");
        assertTrue(response.isSuccess());
        assertEquals("payload", response.getData());
        assertNotNull(response.getMessage());
        assertNotNull(response.getTimestamp());
    }

    @Test
    void successWithCustomMessage() {
        ApiResponse<String> response = ApiResponse.success("payload", "done");
        assertTrue(response.isSuccess());
        assertEquals("done", response.getMessage());
    }

    @Test
    void errorHasNoDataAndIsNotSuccessful() {
        ApiResponse<String> response = ApiResponse.error("failed");
        assertFalse(response.isSuccess());
        assertEquals("failed", response.getMessage());
        assertNull(response.getData());
    }
}
