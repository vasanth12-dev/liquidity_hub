package com.liquidityhub.controller;

import com.liquidityhub.dto.request.CreatePositionRequest;
import com.liquidityhub.dto.request.UpdatePositionRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.PositionResponse;
import com.liquidityhub.dto.response.PositionSummaryResponse;
import com.liquidityhub.service.PositionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Daily cash position endpoints. Position entry is performed by CASH_OPS and
 * confirmation by TREASURY_MANAGER; reads are open to all authenticated roles.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/positions")
@RequiredArgsConstructor
@Tag(name = "Cash Positions", description = "Daily cash position management")
public class PositionController {

    private final PositionService positionService;

    @PostMapping
    @PreAuthorize("hasAnyRole('CASH_OPS', 'TREASURY_ADMIN')")
    @Operation(summary = "Record a daily cash position")
    public ResponseEntity<ApiResponse<PositionResponse>> createPosition(
            @Valid @RequestBody CreatePositionRequest request) {
        PositionResponse response = positionService.createPosition(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Position recorded successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('CASH_OPS', 'TREASURY_ADMIN')")
    @Operation(summary = "Revise a provisional daily cash position")
    public ResponseEntity<ApiResponse<PositionResponse>> updatePosition(
            @PathVariable Long id, @Valid @RequestBody UpdatePositionRequest request) {
        PositionResponse response = positionService.updatePosition(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Position updated successfully"));
    }

    @PutMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Confirm a daily cash position")
    public ResponseEntity<ApiResponse<PositionResponse>> confirmPosition(@PathVariable Long id) {
        PositionResponse response = positionService.confirmPosition(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Position confirmed successfully"));
    }

    @GetMapping
    @Operation(summary = "List all daily cash positions (paged)")
    public ResponseEntity<ApiResponse<Page<PositionResponse>>> getAllPositions(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(positionService.getAllPositions(pageable)));
    }

    @GetMapping("/summary")
    @Operation(summary = "Aggregated position summary for a date and optional entity")
    public ResponseEntity<ApiResponse<PositionSummaryResponse>> getSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long entityId) {
        return ResponseEntity.ok(ApiResponse.success(positionService.getSummary(date, entityId)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a daily cash position by id")
    public ResponseEntity<ApiResponse<PositionResponse>> getPositionById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(positionService.getPositionById(id)));
    }
}
