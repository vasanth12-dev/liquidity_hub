package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.InterestStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of an {@code IntercompanyInterest} accrual.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterestResponse {

    private Long interestId;
    private Long loanId;
    private String accrualPeriod;
    private BigDecimal accruedAmount;
    private BigDecimal settledAmount;
    private LocalDate settlementDate;
    private InterestStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
