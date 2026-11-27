package com.liquidityhub.mapper;

import com.liquidityhub.audit.AuditLog;
import com.liquidityhub.dto.response.AuditResponse;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link AuditLog} and its response DTO.
 */
@Component
public class AuditMapper {

    public AuditResponse toResponse(AuditLog auditLog) {
        if (auditLog == null) {
            return null;
        }
        return AuditResponse.builder()
                .auditId(auditLog.getAuditId())
                .userId(auditLog.getUserId())
                .userEmail(auditLog.getUserEmail())
                .action(auditLog.getAction())
                .entityType(auditLog.getEntityType())
                .recordId(auditLog.getRecordId())
                .oldValue(auditLog.getOldValue())
                .newValue(auditLog.getNewValue())
                .ipAddress(auditLog.getIpAddress())
                .outcome(auditLog.getOutcome())
                .createdAt(auditLog.getCreatedAt())
                .build();
    }
}
