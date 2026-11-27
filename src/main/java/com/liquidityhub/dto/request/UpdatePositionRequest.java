package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Payload for revising a provisional daily cash position. The account and date
 * are immutable; the closing balance is recomputed server-side.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePositionRequest {

    @NotNull(message = "Opening balance is required")
    private BigDecimal openingBalance;

    @NotNull(message = "Total credits is required")
    @PositiveOrZero(message = "Total credits cannot be negative")
    private BigDecimal totalCredits;

    @NotNull(message = "Total debits is required")
    @PositiveOrZero(message = "Total debits cannot be negative")
    private BigDecimal totalDebits;
}
