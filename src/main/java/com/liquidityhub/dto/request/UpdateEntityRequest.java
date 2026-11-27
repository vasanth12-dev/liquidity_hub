package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payload for updating an existing corporate entity's attributes.
 * Status changes are handled separately via the status endpoint.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateEntityRequest {

    @NotBlank(message = "Entity name is required")
    @Size(max = 200, message = "Entity name must not exceed 200 characters")
    private String entityName;

    @Size(max = 100, message = "Registration number must not exceed 100 characters")
    private String registrationNumber;

    @NotBlank(message = "Country is required")
    @Size(min = 2, max = 5, message = "Country must be a 2-5 character ISO code")
    private String country;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 5, message = "Currency must be a 3-5 character ISO code")
    private String currency;

    private Long parentEntityId;

    @Size(max = 50, message = "Treasury region must not exceed 50 characters")
    private String treasuryRegionId;
}
