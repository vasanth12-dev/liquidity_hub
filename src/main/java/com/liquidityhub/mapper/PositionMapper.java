package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.PositionResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.DailyPosition;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link DailyPosition} and its response DTO.
 */
@Component
public class PositionMapper {

    public PositionResponse toResponse(DailyPosition position) {
        if (position == null) {
            return null;
        }
        BankAccount account = position.getAccount();
        CorporateEntity entity = position.getEntity();
        return PositionResponse.builder()
                .positionId(position.getPositionId())
                .accountId(account != null ? account.getAccountId() : null)
                .accountNumber(account != null ? account.getAccountNumber() : null)
                .entityId(entity != null ? entity.getEntityId() : null)
                .entityName(entity != null ? entity.getEntityName() : null)
                .positionDate(position.getPositionDate())
                .currency(position.getCurrency())
                .openingBalance(position.getOpeningBalance())
                .totalCredits(position.getTotalCredits())
                .totalDebits(position.getTotalDebits())
                .closingBalance(position.getClosingBalance())
                .status(position.getStatus())
                .createdAt(position.getCreatedAt())
                .updatedAt(position.getUpdatedAt())
                .build();
    }
}
