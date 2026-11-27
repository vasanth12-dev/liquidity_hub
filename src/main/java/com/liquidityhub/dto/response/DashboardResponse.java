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
 * Aggregated treasury dashboard snapshot for a date and optional entity scope.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardResponse {

    private LocalDate asOfDate;
    private Long entityId;
    private int totalAccounts;
    private BigDecimal totalClosingBalance;
    private Map<String, BigDecimal> closingBalanceByCurrency;
    private int activePlacementCount;
    private BigDecimal activePlacementPrincipal;
    private int activeLoanCount;
    private BigDecimal totalLoanOutstanding;
    private long pendingPaymentCount;
}
