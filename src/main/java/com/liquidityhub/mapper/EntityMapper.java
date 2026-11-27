package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.EntityResponse;
import com.liquidityhub.entity.CorporateEntity;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link CorporateEntity} and its response DTO.
 */
@Component
public class EntityMapper {

    public EntityResponse toResponse(CorporateEntity entity) {
        if (entity == null) {
            return null;
        }
        CorporateEntity parent = entity.getParentEntity();
        return EntityResponse.builder()
                .entityId(entity.getEntityId())
                .entityName(entity.getEntityName())
                .registrationNumber(entity.getRegistrationNumber())
                .country(entity.getCountry())
                .currency(entity.getCurrency())
                .parentEntityId(parent != null ? parent.getEntityId() : null)
                .parentEntityName(parent != null ? parent.getEntityName() : null)
                .treasuryRegionId(entity.getTreasuryRegionId())
                .status(entity.getStatus())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
