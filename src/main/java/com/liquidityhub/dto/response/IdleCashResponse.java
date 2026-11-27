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
 * Idle cash analysis: balances sitting in current accounts that are not put to
 * work, for a date and optional entity scope.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IdleCashResponse {

    private LocalDate asOfDate;
    private Long entityId;
    private int idleAccountCount;
    private BigDecimal totalIdleCash;
    private Map<String, BigDecimal> idleCashByCurrency;
}
