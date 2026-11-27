package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.UserResponse;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link User} entities and their response DTOs.
 * Implemented by hand (rather than generated) to keep the entity-to-DTO
 * projection explicit and free of accidental field exposure.
 */
@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        if (user == null) {
            return null;
        }
        CorporateEntity entity = user.getEntity();
        return UserResponse.builder()
                .userId(user.getUserId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .phone(user.getPhone())
                .entityId(entity != null ? entity.getEntityId() : null)
                .entityName(entity != null ? entity.getEntityName() : null)
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
