package com.liquidityhub.util;

import com.liquidityhub.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Helper methods for resolving the currently authenticated principal and the
 * originating request metadata.
 */
public final class SecurityUtil {

    private SecurityUtil() {
        // Utility class - prevent instantiation.
    }

    public static CustomUserDetails getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof CustomUserDetails userDetails) {
            return userDetails;
        }
        return null;
    }

    public static Long getCurrentUserId() {
        CustomUserDetails current = getCurrentUser();
        return current != null ? current.getUserId() : null;
    }

    public static String getCurrentUserEmail() {
        CustomUserDetails current = getCurrentUser();
        return current != null ? current.getUsername() : null;
    }

    public static Long getCurrentUserEntityId() {
        CustomUserDetails current = getCurrentUser();
        return current != null ? current.getEntityId() : null;
    }

    public static String getClientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        }
        return null;
    }
}
