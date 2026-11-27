package com.liquidityhub.repository;

import com.liquidityhub.audit.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for the immutable {@link AuditLog} trail.
 */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Page<AuditLog> findByEntityTypeAndRecordId(String entityType, Long recordId, Pageable pageable);

    Page<AuditLog> findByUserId(Long userId, Pageable pageable);
}
