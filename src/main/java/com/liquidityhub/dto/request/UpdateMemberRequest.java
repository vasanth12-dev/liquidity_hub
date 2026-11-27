package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.MembershipStatus;
import com.liquidityhub.entity.enums.SweepDirection;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Payload for updating an existing pool membership's balancing parameters and
 * status.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateMemberRequest {

    @NotNull(message = "Target balance is required")
    @PositiveOrZero(message = "Target balance cannot be negative")
    private BigDecimal targetBalance;

    @NotNull(message = "Minimum balance is required")
    @PositiveOrZero(message = "Minimum balance cannot be negative")
    private BigDecimal minimumBalance;

    @NotNull(message = "Sweep direction is required")
    private SweepDirection sweepDirection;

    @NotNull(message = "Status is required")
    private MembershipStatus status;
}
