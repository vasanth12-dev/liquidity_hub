package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.MembershipResponse;
import com.liquidityhub.dto.response.PoolDetailResponse;
import com.liquidityhub.dto.response.PoolResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.PoolMembership;
import com.liquidityhub.entity.PoolStructure;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Manual mapper between pool aggregates and their response DTOs.
 */
@Component
public class PoolMapper {

    public PoolResponse toResponse(PoolStructure pool) {
        if (pool == null) {
            return null;
        }
        BankAccount header = pool.getHeaderAccount();
        return PoolResponse.builder()
                .poolId(pool.getPoolId())
                .poolName(pool.getPoolName())
                .poolType(pool.getPoolType())
                .headerAccountId(header != null ? header.getAccountId() : null)
                .headerAccountNumber(header != null ? header.getAccountNumber() : null)
                .currency(pool.getCurrency())
                .sweepFrequency(pool.getSweepFrequency())
                .status(pool.getStatus())
                .createdAt(pool.getCreatedAt())
                .updatedAt(pool.getUpdatedAt())
                .build();
    }

    public MembershipResponse toMembershipResponse(PoolMembership membership) {
        if (membership == null) {
            return null;
        }
        BankAccount memberAccount = membership.getMemberAccount();
        return MembershipResponse.builder()
                .membershipId(membership.getMembershipId())
                .poolId(membership.getPool() != null ? membership.getPool().getPoolId() : null)
                .memberAccountId(memberAccount != null ? memberAccount.getAccountId() : null)
                .memberAccountNumber(memberAccount != null ? memberAccount.getAccountNumber() : null)
                .targetBalance(membership.getTargetBalance())
                .minimumBalance(membership.getMinimumBalance())
                .sweepDirection(membership.getSweepDirection())
                .status(membership.getStatus())
                .createdAt(membership.getCreatedAt())
                .updatedAt(membership.getUpdatedAt())
                .build();
    }

    public PoolDetailResponse toDetailResponse(PoolStructure pool, List<PoolMembership> members) {
        if (pool == null) {
            return null;
        }
        BankAccount header = pool.getHeaderAccount();
        List<MembershipResponse> memberResponses = members.stream()
                .map(this::toMembershipResponse)
                .toList();
        return PoolDetailResponse.builder()
                .poolId(pool.getPoolId())
                .poolName(pool.getPoolName())
                .poolType(pool.getPoolType())
                .headerAccountId(header != null ? header.getAccountId() : null)
                .headerAccountNumber(header != null ? header.getAccountNumber() : null)
                .currency(pool.getCurrency())
                .sweepFrequency(pool.getSweepFrequency())
                .status(pool.getStatus())
                .members(memberResponses)
                .createdAt(pool.getCreatedAt())
                .updatedAt(pool.getUpdatedAt())
                .build();
    }
}
