package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.MembershipStatus;
import com.liquidityhub.entity.enums.SweepDirection;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code PoolMembership}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipResponse {

    private Long membershipId;
    private Long poolId;
    private Long memberAccountId;
    private String memberAccountNumber;
    private BigDecimal targetBalance;
    private BigDecimal minimumBalance;
    private SweepDirection sweepDirection;
    private MembershipStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
