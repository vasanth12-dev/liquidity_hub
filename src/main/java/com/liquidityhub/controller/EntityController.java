package com.liquidityhub.controller;

import com.liquidityhub.dto.request.CreateEntityRequest;
import com.liquidityhub.dto.request.UpdateEntityRequest;
import com.liquidityhub.dto.request.UpdateEntityStatusRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.EntityResponse;
import com.liquidityhub.service.EntityService;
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

import java.util.List;

/**
 * Corporate entity administration endpoints. Read operations are open to all
 * authenticated roles; mutations are restricted to TREASURY_ADMIN.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/entities")
@RequiredArgsConstructor
@Tag(name = "Corporate Entities", description = "Group entity hierarchy management")
public class EntityController {

    private final EntityService entityService;

    @GetMapping
    @Operation(summary = "List all corporate entities (paged)")
    public ResponseEntity<ApiResponse<Page<EntityResponse>>> getAllEntities(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(entityService.getAllEntities(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a corporate entity by id")
    public ResponseEntity<ApiResponse<EntityResponse>> getEntityById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(entityService.getEntityById(id)));
    }

    @GetMapping("/{id}/children")
    @Operation(summary = "List the direct child entities of an entity")
    public ResponseEntity<ApiResponse<List<EntityResponse>>> getChildren(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(entityService.getChildren(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Create a new corporate entity")
    public ResponseEntity<ApiResponse<EntityResponse>> createEntity(
            @Valid @RequestBody CreateEntityRequest request) {
        EntityResponse response = entityService.createEntity(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Entity created successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Update a corporate entity")
    public ResponseEntity<ApiResponse<EntityResponse>> updateEntity(
            @PathVariable Long id, @Valid @RequestBody UpdateEntityRequest request) {
        EntityResponse response = entityService.updateEntity(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Entity updated successfully"));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Change a corporate entity's lifecycle status")
    public ResponseEntity<ApiResponse<EntityResponse>> updateStatus(
            @PathVariable Long id, @Valid @RequestBody UpdateEntityStatusRequest request) {
        EntityResponse response = entityService.updateStatus(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Entity status updated successfully"));
    }
}
