package com.liquidityhub.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Payload for instructing a rollover of an existing placement.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateRolloverRequest {

    @NotNull(message = "New principal is required")
    @Positive(message = "New principal must be positive")
    private BigDecimal newPrincipal;

    @NotNull(message = "New interest rate is required")
    @Positive(message = "New interest rate must be positive")
    @DecimalMax(value = "100.0", message = "New interest rate cannot exceed 100%")
    private BigDecimal newInterestRate;

    @NotNull(message = "New maturity date is required")
    private LocalDate newMaturityDate;
}
