package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.InterestBasis;
import com.liquidityhub.entity.enums.PlacementStatus;
import com.liquidityhub.entity.enums.PlacementType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code Placement}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlacementResponse {

    private Long placementId;
    private Long entityId;
    private String entityName;
    private Long bankAccountId;
    private String bankAccountNumber;
    private PlacementType placementType;
    private BigDecimal principal;
    private String currency;
    private BigDecimal interestRate;
    private InterestBasis interestBasis;
    private LocalDate placementDate;
    private LocalDate maturityDate;
    private BigDecimal expectedInterest;
    private Long makerUserId;
    private String makerUserName;
    private Long checkerUserId;
    private String checkerUserName;
    private PlacementStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
