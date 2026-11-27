package com.liquidityhub.service;

import com.liquidityhub.dto.request.CreateEntityRequest;
import com.liquidityhub.dto.request.UpdateEntityRequest;
import com.liquidityhub.dto.request.UpdateEntityStatusRequest;
import com.liquidityhub.dto.response.EntityResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Corporate entity administration operations.
 */
public interface EntityService {

    Page<EntityResponse> getAllEntities(Pageable pageable);

    EntityResponse getEntityById(Long entityId);

    List<EntityResponse> getChildren(Long entityId);

    EntityResponse createEntity(CreateEntityRequest request);

    EntityResponse updateEntity(Long entityId, UpdateEntityRequest request);

    EntityResponse updateStatus(Long entityId, UpdateEntityStatusRequest request);
}
