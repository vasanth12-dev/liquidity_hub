package com.liquidityhub.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Payload for creating a new intercompany loan.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateLoanRequest {

    @NotNull(message = "Lender entity id is required")
    private Long lenderEntityId;

    @NotNull(message = "Lender account id is required")
    private Long lenderAccountId;

    @NotNull(message = "Borrower entity id is required")
    private Long borrowerEntityId;

    @NotNull(message = "Borrower account id is required")
    private Long borrowerAccountId;

    @NotNull(message = "Loan amount is required")
    @Positive(message = "Loan amount must be positive")
    private BigDecimal loanAmount;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 5, message = "Currency must be a 3-5 character ISO code")
    private String currency;

    @NotNull(message = "Interest rate is required")
    @Positive(message = "Interest rate must be positive")
    @DecimalMax(value = "100.0", message = "Interest rate cannot exceed 100%")
    private BigDecimal interestRate;

    @NotNull(message = "Value date is required")
    private LocalDate valueDate;

    @NotNull(message = "Maturity date is required")
    private LocalDate maturityDate;
}
