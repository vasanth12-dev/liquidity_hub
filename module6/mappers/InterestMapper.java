package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.InterestResponse;
import com.liquidityhub.entity.IntercompanyInterest;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link IntercompanyInterest} and its response DTO.
 */
@Component
public class InterestMapper {

    public InterestResponse toResponse(IntercompanyInterest interest) {
        if (interest == null) {
            return null;
        }
        return InterestResponse.builder()
                .interestId(interest.getInterestId())
                .loanId(interest.getLoan() != null ? interest.getLoan().getLoanId() : null)
                .accrualPeriod(interest.getAccrualPeriod())
                .accruedAmount(interest.getAccruedAmount())
                .settledAmount(interest.getSettledAmount())
                .settlementDate(interest.getSettlementDate())
                .status(interest.getStatus())
                .createdAt(interest.getCreatedAt())
                .updatedAt(interest.getUpdatedAt())
                .build();
    }
}
