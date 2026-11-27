package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.PoolStatus;
import com.liquidityhub.entity.enums.PoolType;
import com.liquidityhub.entity.enums.SweepFrequency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Detailed projection of a {@code PoolStructure} including its memberships.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PoolDetailResponse {

    private Long poolId;
    private String poolName;
    private PoolType poolType;
    private Long headerAccountId;
    private String headerAccountNumber;
    private String currency;
    private SweepFrequency sweepFrequency;
    private PoolStatus status;
    private List<MembershipResponse> members;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
