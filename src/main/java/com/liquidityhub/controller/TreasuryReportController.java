package com.liquidityhub.controller;

import com.liquidityhub.dto.request.GenerateTreasuryReportRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.TreasuryReportResponse;
import com.liquidityhub.service.TreasuryReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Treasury report endpoints. Generation is restricted to treasury managers and
 * finance controllers; reads are open to all roles.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/reports/treasury")
@RequiredArgsConstructor
@Tag(name = "Treasury Reports", description = "Treasury report generation")
public class TreasuryReportController {

    private final TreasuryReportService treasuryReportService;

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'FINANCE_CONTROLLER', 'TREASURY_ADMIN')")
    @Operation(summary = "Generate a treasury report")
    public ResponseEntity<ApiResponse<TreasuryReportResponse>> generateReport(
            @Valid @RequestBody GenerateTreasuryReportRequest request) {
        TreasuryReportResponse response = treasuryReportService.generateReport(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Treasury report generated successfully"));
    }

    @GetMapping
    @Operation(summary = "List all treasury reports (paged)")
    public ResponseEntity<ApiResponse<Page<TreasuryReportResponse>>> getAllReports(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(treasuryReportService.getAllReports(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a treasury report by id")
    public ResponseEntity<ApiResponse<TreasuryReportResponse>> getReportById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(treasuryReportService.getReportById(id)));
    }
}
