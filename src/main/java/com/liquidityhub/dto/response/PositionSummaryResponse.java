package com.liquidityhub.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Aggregated view of all daily positions for a date and optional entity scope.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PositionSummaryResponse {

    private LocalDate positionDate;
    private Long entityId;
    private int totalAccounts;
    private BigDecimal totalOpeningBalance;
    private BigDecimal totalCredits;
    private BigDecimal totalDebits;
    private BigDecimal totalClosingBalance;
    private Map<String, BigDecimal> closingBalanceByCurrency;
}
