package com.liquidityhub.service.impl;

import com.liquidityhub.dto.response.AuditResponse;
import com.liquidityhub.mapper.AuditMapper;
import com.liquidityhub.repository.AuditLogRepository;
import com.liquidityhub.service.AuditQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only access to the immutable audit trail.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditQueryServiceImpl implements AuditQueryService {

    private final AuditLogRepository auditLogRepository;
    private final AuditMapper auditMapper;

    @Override
    @Transactional(readOnly = true)
    public Page<AuditResponse> getAllAuditLogs(Pageable pageable) {
        return auditLogRepository.findAll(pageable).map(auditMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AuditResponse> getAuditLogsForEntity(String entityType, Long recordId, Pageable pageable) {
        return auditLogRepository.findByEntityTypeAndRecordId(entityType, recordId, pageable)
                .map(auditMapper::toResponse);
    }
}
