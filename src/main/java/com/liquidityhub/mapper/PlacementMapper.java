package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.PlacementResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link Placement} and its response DTO.
 */
@Component
public class PlacementMapper {

    public PlacementResponse toResponse(Placement placement) {
        if (placement == null) {
            return null;
        }
        CorporateEntity entity = placement.getEntity();
        BankAccount account = placement.getBankAccount();
        User maker = placement.getMakerUser();
        User checker = placement.getCheckerUser();
        return PlacementResponse.builder()
                .placementId(placement.getPlacementId())
                .entityId(entity != null ? entity.getEntityId() : null)
                .entityName(entity != null ? entity.getEntityName() : null)
                .bankAccountId(account != null ? account.getAccountId() : null)
                .bankAccountNumber(account != null ? account.getAccountNumber() : null)
                .placementType(placement.getPlacementType())
                .principal(placement.getPrincipal())
                .currency(placement.getCurrency())
                .interestRate(placement.getInterestRate())
                .interestBasis(placement.getInterestBasis())
                .placementDate(placement.getPlacementDate())
                .maturityDate(placement.getMaturityDate())
                .expectedInterest(placement.getExpectedInterest())
                .makerUserId(maker != null ? maker.getUserId() : null)
                .makerUserName(maker != null ? maker.getName() : null)
                .checkerUserId(checker != null ? checker.getUserId() : null)
                .checkerUserName(checker != null ? checker.getName() : null)
                .status(placement.getStatus())
                .createdAt(placement.getCreatedAt())
                .updatedAt(placement.getUpdatedAt())
                .build();
    }
}
