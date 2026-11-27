package com.liquidityhub.service;

import com.liquidityhub.dto.response.AuditResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Read-side queries over the immutable audit trail.
 */
public interface AuditQueryService {

    Page<AuditResponse> getAllAuditLogs(Pageable pageable);

    Page<AuditResponse> getAuditLogsForEntity(String entityType, Long recordId, Pageable pageable);
}
