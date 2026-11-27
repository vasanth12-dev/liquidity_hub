package com.liquidityhub.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Read-only projection of an {@code AuditLog} entry.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditResponse {

    private Long auditId;
    private Long userId;
    private String userEmail;
    private String action;
    private String entityType;
    private Long recordId;
    private String oldValue;
    private String newValue;
    private String ipAddress;
    private String outcome;
    private LocalDateTime createdAt;
}
