package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Payload for recording a repayment against an intercompany loan.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RepayLoanRequest {

    @NotNull(message = "Repayment amount is required")
    @Positive(message = "Repayment amount must be positive")
    private BigDecimal amount;
}
