package com.liquidityhub.controller;

import com.liquidityhub.dto.request.AddMemberRequest;
import com.liquidityhub.dto.request.CreatePoolRequest;
import com.liquidityhub.dto.request.UpdateMemberRequest;
import com.liquidityhub.dto.request.UpdatePoolRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.MembershipResponse;
import com.liquidityhub.dto.response.PoolDetailResponse;
import com.liquidityhub.dto.response.PoolResponse;
import com.liquidityhub.dto.response.SweepResponse;
import com.liquidityhub.service.PoolService;
import com.liquidityhub.service.SweepService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pool structure, membership and sweep endpoints. Pool administration is
 * restricted to TREASURY_ADMIN; sweeps may be triggered by analysts/managers.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/pools")
@RequiredArgsConstructor
@Tag(name = "Cash Pools", description = "Pool structure, membership and sweep management")
public class PoolController {

    private final PoolService poolService;
    private final SweepService sweepService;

    @GetMapping
    @Operation(summary = "List all pools (paged)")
    public ResponseEntity<ApiResponse<Page<PoolResponse>>> getAllPools(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(poolService.getAllPools(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a pool with its memberships")
    public ResponseEntity<ApiResponse<PoolDetailResponse>> getPoolById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(poolService.getPoolById(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Create a new pool structure")
    public ResponseEntity<ApiResponse<PoolResponse>> createPool(
            @Valid @RequestBody CreatePoolRequest request) {
        PoolResponse response = poolService.createPool(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Pool created successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Update a pool structure")
    public ResponseEntity<ApiResponse<PoolResponse>> updatePool(
            @PathVariable Long id, @Valid @RequestBody UpdatePoolRequest request) {
        PoolResponse response = poolService.updatePool(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Pool updated successfully"));
    }

    @PutMapping("/{id}/suspend")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Suspend a pool")
    public ResponseEntity<ApiResponse<Void>> suspendPool(@PathVariable Long id) {
        poolService.suspendPool(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Pool suspended successfully"));
    }

    @PostMapping("/{id}/members")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Add a member account to a pool")
    public ResponseEntity<ApiResponse<MembershipResponse>> addMember(
            @PathVariable Long id, @Valid @RequestBody AddMemberRequest request) {
        MembershipResponse response = poolService.addMember(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Member added successfully"));
    }

    @PutMapping("/{id}/members/{memberId}")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Update a pool membership")
    public ResponseEntity<ApiResponse<MembershipResponse>> updateMember(
            @PathVariable Long id, @PathVariable Long memberId,
            @Valid @RequestBody UpdateMemberRequest request) {
        MembershipResponse response = poolService.updateMember(id, memberId, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Member updated successfully"));
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Remove (deactivate) a pool membership")
    public ResponseEntity<Void> removeMember(@PathVariable Long id, @PathVariable Long memberId) {
        poolService.removeMember(id, memberId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/sweep")
    @PreAuthorize("hasAnyRole('TREASURY_ANALYST', 'TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Execute a sweep for a pool")
    public ResponseEntity<ApiResponse<SweepResponse>> executeSweep(@PathVariable Long id) {
        SweepResponse response = sweepService.executeSweep(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Sweep executed successfully"));
    }

    @GetMapping("/{id}/sweeps")
    @Operation(summary = "List sweep executions for a pool (paged)")
    public ResponseEntity<ApiResponse<Page<SweepResponse>>> getSweeps(
            @PathVariable Long id, @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(sweepService.getSweeps(id, pageable)));
    }
}
