package com.liquidityhub.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * A single maturity bucket within a placement maturity ladder.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaturityBucketResponse {

    private String label;
    private int fromDays;
    private int toDays;
    private int placementCount;
    private BigDecimal totalPrincipal;
    private BigDecimal totalExpectedInterest;
}
