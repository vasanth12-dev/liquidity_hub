package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Payload for settling all or part of an accrued interest amount.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SettleInterestRequest {

    @NotNull(message = "Settlement amount is required")
    @Positive(message = "Settlement amount must be positive")
    private BigDecimal settlementAmount;
}
