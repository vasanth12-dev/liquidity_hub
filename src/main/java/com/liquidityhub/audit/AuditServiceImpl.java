package com.liquidityhub.audit;

import com.liquidityhub.constants.AppConstants;
import com.liquidityhub.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Asynchronous, transactional implementation of {@link AuditService}.
 * Failures during auditing are logged but never propagated to the caller.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final AuditLogRepository auditLogRepository;

    @Override
    @Async
    @Transactional
    public void log(Long userId, String userEmail, String action, String entityType,
                    Long recordId, String oldValue, String newValue, String ipAddress, String outcome) {
        try {
            AuditLog entry = AuditLog.builder()
                    .userId(userId)
                    .userEmail(userEmail)
                    .action(action)
                    .entityType(entityType)
                    .recordId(recordId)
                    .oldValue(oldValue)
                    .newValue(newValue)
                    .ipAddress(ipAddress)
                    .outcome(outcome)
                    .build();
            auditLogRepository.save(entry);
            log.info("Audit recorded: action={} entityType={} recordId={} user={} outcome={}",
                    action, entityType, recordId, userEmail, outcome);
        } catch (Exception ex) {
            log.error("Failed to persist audit record for action={} entityType={}", action, entityType, ex);
        }
    }

    @Override
    public void logSuccess(Long userId, String userEmail, String action, String entityType,
                           Long recordId, String ipAddress) {
        log(userId, userEmail, action, entityType, recordId, null, null, ipAddress,
                AppConstants.OUTCOME_SUCCESS);
    }
}
