package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payload for opening a new bank account.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateAccountRequest {

    @NotNull(message = "Entity id is required")
    private Long entityId;

    @NotBlank(message = "Bank name is required")
    @Size(max = 200, message = "Bank name must not exceed 200 characters")
    private String bankName;

    @Size(max = 200, message = "Branch name must not exceed 200 characters")
    private String branchName;

    @NotBlank(message = "Account number is required")
    @Size(max = 50, message = "Account number must not exceed 50 characters")
    private String accountNumber;

    @Size(max = 34, message = "IBAN must not exceed 34 characters")
    private String iban;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 5, message = "Currency must be a 3-5 character ISO code")
    private String currency;

    @NotNull(message = "Account type is required")
    private AccountType accountType;

    @Size(max = 500, message = "Purpose must not exceed 500 characters")
    private String purpose;
}
