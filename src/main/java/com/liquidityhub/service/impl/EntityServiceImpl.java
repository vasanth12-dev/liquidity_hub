package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.CreateEntityRequest;
import com.liquidityhub.dto.request.UpdateEntityRequest;
import com.liquidityhub.dto.request.UpdateEntityStatusRequest;
import com.liquidityhub.dto.response.EntityResponse;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.enums.EntityStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.DuplicateResourceException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.EntityMapper;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.service.EntityService;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Corporate entity administration: hierarchy management, creation, updates and
 * lifecycle status changes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EntityServiceImpl implements EntityService {

    private static final String ENTITY_TYPE = "ENTITY";

    private final CorporateEntityRepository entityRepository;
    private final EntityMapper entityMapper;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public Page<EntityResponse> getAllEntities(Pageable pageable) {
        return entityRepository.findAll(pageable).map(entityMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public EntityResponse getEntityById(Long entityId) {
        return entityMapper.toResponse(findEntityOrThrow(entityId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EntityResponse> getChildren(Long entityId) {
        findEntityOrThrow(entityId);
        return entityRepository.findByParentEntity_EntityId(entityId).stream()
                .map(entityMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public EntityResponse createEntity(CreateEntityRequest request) {
        if (entityRepository.existsByEntityNameIgnoreCase(request.getEntityName())) {
            log.warn("Entity creation rejected: duplicate name {}", request.getEntityName());
            throw new DuplicateResourceException("CorporateEntity", "name", request.getEntityName());
        }

        CorporateEntity parent = resolveParent(request.getParentEntityId());

        CorporateEntity entity = CorporateEntity.builder()
                .entityName(request.getEntityName())
                .registrationNumber(request.getRegistrationNumber())
                .country(request.getCountry())
                .currency(request.getCurrency())
                .parentEntity(parent)
                .treasuryRegionId(request.getTreasuryRegionId())
                .status(EntityStatus.ACTIVE)
                .build();

        CorporateEntity saved = entityRepository.save(entity);
        log.info("Corporate entity created: {} (id={})", saved.getEntityName(), saved.getEntityId());
        recordAudit(AuditAction.ENTITY_CREATED, saved.getEntityId());
        return entityMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public EntityResponse updateEntity(Long entityId, UpdateEntityRequest request) {
        CorporateEntity entity = findEntityOrThrow(entityId);

        CorporateEntity parent = resolveParent(request.getParentEntityId());
        if (parent != null && parent.getEntityId().equals(entityId)) {
            throw new BusinessRuleViolationException("An entity cannot be its own parent");
        }

        entity.setEntityName(request.getEntityName());
        entity.setRegistrationNumber(request.getRegistrationNumber());
        entity.setCountry(request.getCountry());
        entity.setCurrency(request.getCurrency());
        entity.setParentEntity(parent);
        entity.setTreasuryRegionId(request.getTreasuryRegionId());

        CorporateEntity saved = entityRepository.save(entity);
        log.info("Corporate entity {} updated by {}", entityId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.ENTITY_UPDATED, saved.getEntityId());
        return entityMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public EntityResponse updateStatus(Long entityId, UpdateEntityStatusRequest request) {
        CorporateEntity entity = findEntityOrThrow(entityId);
        entity.setStatus(request.getStatus());
        CorporateEntity saved = entityRepository.save(entity);
        log.info("Corporate entity {} status changed to {} by {}",
                entityId, request.getStatus(), SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.ENTITY_STATUS_CHANGED, saved.getEntityId());
        return entityMapper.toResponse(saved);
    }

    private CorporateEntity findEntityOrThrow(Long entityId) {
        return entityRepository.findById(entityId)
                .orElseThrow(() -> new ResourceNotFoundException("CorporateEntity", "id", entityId));
    }

    private CorporateEntity resolveParent(Long parentEntityId) {
        if (parentEntityId == null) {
            return null;
        }
        return entityRepository.findById(parentEntityId)
                .orElseThrow(() -> new ResourceNotFoundException("CorporateEntity", "id", parentEntityId));
    }

    private void recordAudit(String action, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, ENTITY_TYPE, recordId, SecurityUtil.getClientIp());
    }
}
