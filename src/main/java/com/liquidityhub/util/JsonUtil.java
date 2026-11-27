package com.liquidityhub.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.liquidityhub.exception.BusinessRuleViolationException;

/**
 * Lightweight helper for serialising small computed structures (e.g. FX
 * exposure maps, report metrics) into the JSON {@code TEXT} columns used across
 * the platform.
 *
 * <p>The mapper auto-registers the JSR-310 module (jackson-datatype-jsr310,
 * on the classpath via Spring Boot) so Java 8 date/time types such as
 * {@link java.time.LocalDate} serialise as ISO-8601 strings rather than failing.
 */
public final class JsonUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private JsonUtil() {
        // Utility class - prevent instantiation.
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new BusinessRuleViolationException("Failed to serialise data to JSON: " + ex.getMessage());
        }
    }
}
