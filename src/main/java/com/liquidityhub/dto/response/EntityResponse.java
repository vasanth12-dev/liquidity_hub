package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.EntityStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code CorporateEntity}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EntityResponse {

    private Long entityId;
    private String entityName;
    private String registrationNumber;
    private String country;
    private String currency;
    private Long parentEntityId;
    private String parentEntityName;
    private String treasuryRegionId;
    private EntityStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
