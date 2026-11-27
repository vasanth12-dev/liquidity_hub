package com.liquidityhub.dto.request;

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
 * Payload for creating a payment instruction. The payment method must be one of
 * WIRE, ACH, SEPA, INTERNAL or BOOK_TRANSFER.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreatePaymentRequest {

    @NotNull(message = "Initiating entity id is required")
    private Long initiatingEntityId;

    @NotNull(message = "Paying account id is required")
    private Long payingAccountId;

    @NotNull(message = "Paying entity id is required")
    private Long payingEntityId;

    @NotBlank(message = "Beneficiary name is required")
    @Size(max = 200, message = "Beneficiary name must not exceed 200 characters")
    private String beneficiaryName;

    @NotBlank(message = "Beneficiary account reference is required")
    @Size(max = 100, message = "Beneficiary account reference must not exceed 100 characters")
    private String beneficiaryAccountRef;

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be positive")
    private BigDecimal amount;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 5, message = "Currency must be a 3-5 character ISO code")
    private String currency;

    @NotNull(message = "Payment date is required")
    private LocalDate paymentDate;

    @NotBlank(message = "Purpose is required")
    @Size(max = 500, message = "Purpose must not exceed 500 characters")
    private String purpose;

    @NotBlank(message = "Payment method is required")
    @Size(max = 20, message = "Payment method must not exceed 20 characters")
    private String paymentMethod;
}
