package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.EntityStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payload for changing a corporate entity's lifecycle status.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateEntityStatusRequest {

    @NotNull(message = "Status is required")
    private EntityStatus status;
}
