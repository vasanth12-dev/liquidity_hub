package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.RolloverStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code PlacementRollover}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RolloverResponse {

    private Long rolloverId;
    private Long placementId;
    private Long newPlacementId;
    private LocalDate rolloverDate;
    private BigDecimal newPrincipal;
    private BigDecimal newInterestRate;
    private LocalDate newMaturityDate;
    private Long authorisedById;
    private String authorisedByName;
    private RolloverStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
