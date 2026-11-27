package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.SweepDirection;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Payload for adding a member account to a pool.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AddMemberRequest {

    @NotNull(message = "Member account id is required")
    private Long memberAccountId;

    @NotNull(message = "Target balance is required")
    @PositiveOrZero(message = "Target balance cannot be negative")
    private BigDecimal targetBalance;

    @NotNull(message = "Minimum balance is required")
    @PositiveOrZero(message = "Minimum balance cannot be negative")
    private BigDecimal minimumBalance;

    @NotNull(message = "Sweep direction is required")
    private SweepDirection sweepDirection;
}
