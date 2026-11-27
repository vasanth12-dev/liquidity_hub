package com.liquidityhub.audit;

/**
 * Records immutable audit trail entries. Implementations persist asynchronously
 * so that auditing never blocks the primary request thread.
 */
public interface AuditService {

    /**
     * Persist a fully specified audit record.
     *
     * @param userId     id of the acting user
     * @param userEmail  email snapshot of the acting user
     * @param action     one of {@code AuditAction} constants
     * @param entityType domain object type affected
     * @param recordId   id of the affected record (nullable)
     * @param oldValue   JSON snapshot before the change (nullable)
     * @param newValue   JSON snapshot after the change (nullable)
     * @param ipAddress  originating client IP (nullable)
     * @param outcome    SUCCESS or FAILURE
     */
    void log(Long userId, String userEmail, String action, String entityType,
             Long recordId, String oldValue, String newValue, String ipAddress, String outcome);

    /**
     * Convenience overload for a successful action with no value snapshots.
     */
    void logSuccess(Long userId, String userEmail, String action, String entityType,
                    Long recordId, String ipAddress);
}
