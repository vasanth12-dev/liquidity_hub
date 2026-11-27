package com.liquidityhub.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Utilisation snapshot for a single pool structure.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PoolUtilResponse {

    private Long poolId;
    private String poolName;
    private Long headerAccountId;
    private int activeMemberCount;
    private BigDecimal totalTargetBalance;
    private BigDecimal totalMemberBalance;
    private BigDecimal utilisationPercent;
}
