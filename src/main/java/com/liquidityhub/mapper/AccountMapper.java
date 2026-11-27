package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.AccountResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link BankAccount} and its response DTO.
 */
@Component
public class AccountMapper {

    public AccountResponse toResponse(BankAccount account) {
        if (account == null) {
            return null;
        }
        CorporateEntity entity = account.getEntity();
        return AccountResponse.builder()
                .accountId(account.getAccountId())
                .entityId(entity != null ? entity.getEntityId() : null)
                .entityName(entity != null ? entity.getEntityName() : null)
                .bankName(account.getBankName())
                .branchName(account.getBranchName())
                .accountNumber(account.getAccountNumber())
                .iban(account.getIban())
                .currency(account.getCurrency())
                .accountType(account.getAccountType())
                .purpose(account.getPurpose())
                .status(account.getStatus())
                .createdAt(account.getCreatedAt())
                .updatedAt(account.getUpdatedAt())
                .build();
    }
}
