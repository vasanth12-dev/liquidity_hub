package com.liquidityhub.controller;

import com.liquidityhub.dto.request.CreatePlacementRequest;
import com.liquidityhub.dto.request.CreateRolloverRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.MaturityLadderResponse;
import com.liquidityhub.dto.response.PlacementResponse;
import com.liquidityhub.dto.response.RolloverResponse;
import com.liquidityhub.service.PlacementService;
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
 * Placement and rollover endpoints. Creation is performed by analysts;
 * approval and withdrawal by managers; reads are open to all roles.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/placements")
@RequiredArgsConstructor
@Tag(name = "Placements", description = "Treasury placement and rollover management")
public class PlacementController {

    private final PlacementService placementService;

    @PostMapping
    @PreAuthorize("hasAnyRole('TREASURY_ANALYST', 'TREASURY_ADMIN')")
    @Operation(summary = "Create a placement (pending approval)")
    public ResponseEntity<ApiResponse<PlacementResponse>> createPlacement(
            @Valid @RequestBody CreatePlacementRequest request) {
        PlacementResponse response = placementService.createPlacement(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Placement created successfully"));
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Approve a pending placement")
    public ResponseEntity<ApiResponse<PlacementResponse>> approvePlacement(@PathVariable Long id) {
        PlacementResponse response = placementService.approvePlacement(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Placement approved successfully"));
    }

    @PutMapping("/{id}/withdraw")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Withdraw an active placement prematurely")
    public ResponseEntity<ApiResponse<PlacementResponse>> withdrawPlacement(@PathVariable Long id) {
        PlacementResponse response = placementService.withdrawPlacement(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Placement withdrawn successfully"));
    }

    @GetMapping
    @Operation(summary = "List all placements (paged)")
    public ResponseEntity<ApiResponse<Page<PlacementResponse>>> getAllPlacements(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(placementService.getAllPlacements(pageable)));
    }

    @GetMapping("/maturity-ladder")
    @Operation(summary = "Active placement maturity ladder")
    public ResponseEntity<ApiResponse<MaturityLadderResponse>> getMaturityLadder() {
        return ResponseEntity.ok(ApiResponse.success(placementService.getMaturityLadder()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a placement by id")
    public ResponseEntity<ApiResponse<PlacementResponse>> getPlacementById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(placementService.getPlacementById(id)));
    }

    @PostMapping("/{id}/rollover")
    @PreAuthorize("hasAnyRole('TREASURY_ANALYST', 'TREASURY_ADMIN')")
    @Operation(summary = "Instruct a rollover of a placement")
    public ResponseEntity<ApiResponse<RolloverResponse>> createRollover(
            @PathVariable Long id, @Valid @RequestBody CreateRolloverRequest request) {
        RolloverResponse response = placementService.createRollover(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Rollover created successfully"));
    }

    @PutMapping("/rollovers/{id}/approve")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Approve and execute a rollover")
    public ResponseEntity<ApiResponse<RolloverResponse>> approveRollover(@PathVariable Long id) {
        RolloverResponse response = placementService.approveRollover(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Rollover approved successfully"));
    }
}
