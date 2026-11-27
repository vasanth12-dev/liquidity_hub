package com.liquidityhub.controller;

import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.DashboardResponse;
import com.liquidityhub.dto.response.FXExposureResponse;
import com.liquidityhub.dto.response.IdleCashResponse;
import com.liquidityhub.dto.response.MaturityLadderResponse;
import com.liquidityhub.dto.response.PaymentVolumeResponse;
import com.liquidityhub.dto.response.PoolUtilResponse;
import com.liquidityhub.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only treasury analytics endpoints.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Tag(name = "Analytics", description = "Treasury analytics and insights")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/dashboard")
    @Operation(summary = "Treasury dashboard snapshot")
    public ResponseEntity<ApiResponse<DashboardResponse>> getDashboard(
            @RequestParam(required = false) Long entityId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.success(analyticsService.getDashboard(entityId, date)));
    }

    @GetMapping("/placement-ladder")
    @Operation(summary = "Active placement maturity ladder")
    public ResponseEntity<ApiResponse<MaturityLadderResponse>> getPlacementLadder() {
        return ResponseEntity.ok(ApiResponse.success(analyticsService.getPlacementLadder()));
    }

    @GetMapping("/pool-utilisation")
    @Operation(summary = "Pool utilisation across active pools")
    public ResponseEntity<ApiResponse<List<PoolUtilResponse>>> getPoolUtilisation() {
        return ResponseEntity.ok(ApiResponse.success(analyticsService.getPoolUtilisation()));
    }

    @GetMapping("/idle-cash")
    @Operation(summary = "Idle cash analysis")
    public ResponseEntity<ApiResponse<IdleCashResponse>> getIdleCash(
            @RequestParam(required = false) Long entityId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.success(analyticsService.getIdleCash(entityId, date)));
    }

    @GetMapping("/fx-exposure")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'FINANCE_CONTROLLER', 'TREASURY_ADMIN')")
    @Operation(summary = "Net FX exposure by currency")
    public ResponseEntity<ApiResponse<FXExposureResponse>> getFxExposure(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.success(analyticsService.getFxExposure(date)));
    }

    @GetMapping("/payment-volume")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'FINANCE_CONTROLLER', 'TREASURY_ADMIN')")
    @Operation(summary = "Payment volume over a period")
    public ResponseEntity<ApiResponse<PaymentVolumeResponse>> getPaymentVolume(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(analyticsService.getPaymentVolume(from, to)));
    }
}
