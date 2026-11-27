package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.AuthorisationLevel;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Payload for adding an authorised signatory to a bank account.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateSignatoryRequest {

    @NotNull(message = "User id is required")
    private Long userId;

    @NotNull(message = "Authorisation level is required")
    private AuthorisationLevel authorisationLevel;

    @NotNull(message = "Effective date is required")
    private LocalDate effectiveDate;
}
