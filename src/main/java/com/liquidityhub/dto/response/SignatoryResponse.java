package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.AuthorisationLevel;
import com.liquidityhub.entity.enums.SignatoryStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of an {@code AccountSignatory} mandate.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SignatoryResponse {

    private Long signatoryId;
    private Long accountId;
    private Long userId;
    private String userName;
    private AuthorisationLevel authorisationLevel;
    private LocalDate effectiveDate;
    private SignatoryStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
