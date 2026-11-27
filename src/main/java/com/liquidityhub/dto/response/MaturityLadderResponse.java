package com.liquidityhub.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The maturity ladder of active placements, bucketed by days to maturity.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MaturityLadderResponse {

    private LocalDate asOfDate;
    private int totalActivePlacements;
    private BigDecimal totalPrincipal;
    private BigDecimal totalExpectedInterest;
    private List<MaturityBucketResponse> buckets;
}
