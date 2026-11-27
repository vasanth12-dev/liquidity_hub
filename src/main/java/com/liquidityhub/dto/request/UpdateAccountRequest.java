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
 * Payload for updating a bank account's mutable attributes. The account number,
 * currency and owning entity are immutable and not editable here.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateAccountRequest {

    @NotBlank(message = "Bank name is required")
    @Size(max = 200, message = "Bank name must not exceed 200 characters")
    private String bankName;

    @Size(max = 200, message = "Branch name must not exceed 200 characters")
    private String branchName;

    @Size(max = 34, message = "IBAN must not exceed 34 characters")
    private String iban;

    @NotNull(message = "Account type is required")
    private AccountType accountType;

    @Size(max = 500, message = "Purpose must not exceed 500 characters")
    private String purpose;
}
