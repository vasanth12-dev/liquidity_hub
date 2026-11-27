package com.liquidityhub.controller;

import com.liquidityhub.dto.request.GenerateCashReportRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.CashReportResponse;
import com.liquidityhub.service.CashReportService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consolidated cash report endpoints. Generation is performed by treasury
 * managers and finance controllers; finalisation by finance controllers.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/reports/cash")
@RequiredArgsConstructor
@Tag(name = "Cash Reports", description = "Consolidated cash report generation")
public class CashReportController {

    private final CashReportService cashReportService;

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'FINANCE_CONTROLLER', 'TREASURY_ADMIN')")
    @Operation(summary = "Generate a consolidated cash report")
    public ResponseEntity<ApiResponse<CashReportResponse>> generateReport(
            @Valid @RequestBody GenerateCashReportRequest request) {
        CashReportResponse response = cashReportService.generateReport(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Cash report generated successfully"));
    }

    @PutMapping("/{id}/finalise")
    @PreAuthorize("hasAnyRole('FINANCE_CONTROLLER', 'TREASURY_ADMIN')")
    @Operation(summary = "Finalise a consolidated cash report")
    public ResponseEntity<ApiResponse<CashReportResponse>> finaliseReport(@PathVariable Long id) {
        CashReportResponse response = cashReportService.finaliseReport(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Cash report finalised successfully"));
    }

    @GetMapping
    @Operation(summary = "List all consolidated cash reports (paged)")
    public ResponseEntity<ApiResponse<Page<CashReportResponse>>> getAllReports(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(cashReportService.getAllReports(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a consolidated cash report by id")
    public ResponseEntity<ApiResponse<CashReportResponse>> getReportById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(cashReportService.getReportById(id)));
    }
}
