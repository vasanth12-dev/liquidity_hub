package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Payload for recording a daily cash position. The closing balance is computed
 * server-side and is never supplied by the client.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreatePositionRequest {

    @NotNull(message = "Account id is required")
    private Long accountId;

    @NotNull(message = "Position date is required")
    private LocalDate positionDate;

    @NotNull(message = "Opening balance is required")
    private BigDecimal openingBalance;

    @NotNull(message = "Total credits is required")
    @PositiveOrZero(message = "Total credits cannot be negative")
    private BigDecimal totalCredits;

    @NotNull(message = "Total debits is required")
    @PositiveOrZero(message = "Total debits cannot be negative")
    private BigDecimal totalDebits;
}
