package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.SweepStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code SweepExecution}. Used both as the result of
 * triggering a sweep and when listing historical sweep runs.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SweepResponse {

    private Long sweepId;
    private Long poolId;
    private String poolName;
    private LocalDate executionDate;
    private BigDecimal totalSweepAmount;
    private int membersSwept;
    private BigDecimal headerBalanceAfter;
    private Long triggeredByUserId;
    private String triggeredByUserName;
    private SweepStatus status;
    private LocalDateTime createdAt;
}
