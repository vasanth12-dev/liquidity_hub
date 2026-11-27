package com.liquidityhub.controller;

import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.AuditResponse;
import com.liquidityhub.service.AuditQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only audit trail endpoints, restricted to administrators and finance
 * controllers.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
@Tag(name = "Audit", description = "Audit trail queries")
public class AuditController {

    private final AuditQueryService auditQueryService;

    @GetMapping
    @PreAuthorize("hasAnyRole('TREASURY_ADMIN', 'FINANCE_CONTROLLER')")
    @Operation(summary = "List all audit log entries (paged)")
    public ResponseEntity<ApiResponse<Page<AuditResponse>>> getAllAuditLogs(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(auditQueryService.getAllAuditLogs(pageable)));
    }

    @GetMapping("/entity/{type}/{id}")
    @PreAuthorize("hasAnyRole('TREASURY_ADMIN', 'FINANCE_CONTROLLER')")
    @Operation(summary = "List audit log entries for a specific record")
    public ResponseEntity<ApiResponse<Page<AuditResponse>>> getAuditLogsForEntity(
            @PathVariable String type, @PathVariable Long id,
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.success(auditQueryService.getAuditLogsForEntity(type, id, pageable)));
    }
}
