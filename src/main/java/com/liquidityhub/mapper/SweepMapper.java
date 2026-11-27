package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.SweepResponse;
import com.liquidityhub.entity.PoolStructure;
import com.liquidityhub.entity.SweepExecution;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link SweepExecution} and its response DTO.
 */
@Component
public class SweepMapper {

    public SweepResponse toResponse(SweepExecution sweep) {
        if (sweep == null) {
            return null;
        }
        PoolStructure pool = sweep.getPool();
        User triggeredBy = sweep.getTriggeredByUser();
        return SweepResponse.builder()
                .sweepId(sweep.getSweepId())
                .poolId(pool != null ? pool.getPoolId() : null)
                .poolName(pool != null ? pool.getPoolName() : null)
                .executionDate(sweep.getExecutionDate())
                .totalSweepAmount(sweep.getTotalSweepAmount())
                .membersSwept(sweep.getMembersSwept())
                .headerBalanceAfter(sweep.getHeaderBalanceAfter())
                .triggeredByUserId(triggeredBy != null ? triggeredBy.getUserId() : null)
                .triggeredByUserName(triggeredBy != null ? triggeredBy.getName() : null)
                .status(sweep.getStatus())
                .createdAt(sweep.getCreatedAt())
                .build();
    }
}
