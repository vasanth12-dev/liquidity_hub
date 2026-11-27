package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.AccountStatus;
import com.liquidityhub.entity.enums.AccountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code BankAccount}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountResponse {

    private Long accountId;
    private Long entityId;
    private String entityName;
    private String bankName;
    private String branchName;
    private String accountNumber;
    private String iban;
    private String currency;
    private AccountType accountType;
    private String purpose;
    private AccountStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
