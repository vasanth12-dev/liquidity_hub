package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.InterestResponse;
import com.liquidityhub.dto.response.LoanDetailResponse;
import com.liquidityhub.dto.response.LoanResponse;
import com.liquidityhub.entity.IntercompanyInterest;
import com.liquidityhub.entity.IntercompanyLoan;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Manual mapper between {@link IntercompanyLoan} and its response DTOs.
 */
@Component
public class LoanMapper {

    private final InterestMapper interestMapper;

    public LoanMapper(InterestMapper interestMapper) {
        this.interestMapper = interestMapper;
    }

    public LoanResponse toResponse(IntercompanyLoan loan) {
        if (loan == null) {
            return null;
        }
        User maker = loan.getMakerUser();
        User checker = loan.getCheckerUser();
        return LoanResponse.builder()
                .loanId(loan.getLoanId())
                .loanReference(loan.getLoanReference())
                .lenderEntityId(loan.getLenderEntity() != null ? loan.getLenderEntity().getEntityId() : null)
                .lenderEntityName(loan.getLenderEntity() != null ? loan.getLenderEntity().getEntityName() : null)
                .lenderAccountId(loan.getLenderAccount() != null ? loan.getLenderAccount().getAccountId() : null)
                .borrowerEntityId(loan.getBorrowerEntity() != null ? loan.getBorrowerEntity().getEntityId() : null)
                .borrowerEntityName(loan.getBorrowerEntity() != null ? loan.getBorrowerEntity().getEntityName() : null)
                .borrowerAccountId(loan.getBorrowerAccount() != null ? loan.getBorrowerAccount().getAccountId() : null)
                .loanAmount(loan.getLoanAmount())
                .currency(loan.getCurrency())
                .interestRate(loan.getInterestRate())
                .valueDate(loan.getValueDate())
                .maturityDate(loan.getMaturityDate())
                .outstandingBalance(loan.getOutstandingBalance())
                .totalRepaid(loan.getTotalRepaid())
                .makerUserId(maker != null ? maker.getUserId() : null)
                .makerUserName(maker != null ? maker.getName() : null)
                .checkerUserId(checker != null ? checker.getUserId() : null)
                .checkerUserName(checker != null ? checker.getName() : null)
                .status(loan.getStatus())
                .createdAt(loan.getCreatedAt())
                .updatedAt(loan.getUpdatedAt())
                .build();
    }

    public LoanDetailResponse toDetailResponse(IntercompanyLoan loan, List<IntercompanyInterest> accruals) {
        if (loan == null) {
            return null;
        }
        User maker = loan.getMakerUser();
        User checker = loan.getCheckerUser();

        BigDecimal totalAccrued = BigDecimal.ZERO;
        BigDecimal totalSettled = BigDecimal.ZERO;
        for (IntercompanyInterest accrual : accruals) {
            totalAccrued = totalAccrued.add(accrual.getAccruedAmount());
            totalSettled = totalSettled.add(accrual.getSettledAmount());
        }
        List<InterestResponse> accrualResponses = accruals.stream()
                .map(interestMapper::toResponse)
                .toList();

        return LoanDetailResponse.builder()
                .loanId(loan.getLoanId())
                .loanReference(loan.getLoanReference())
                .lenderEntityId(loan.getLenderEntity() != null ? loan.getLenderEntity().getEntityId() : null)
                .lenderEntityName(loan.getLenderEntity() != null ? loan.getLenderEntity().getEntityName() : null)
                .lenderAccountId(loan.getLenderAccount() != null ? loan.getLenderAccount().getAccountId() : null)
                .borrowerEntityId(loan.getBorrowerEntity() != null ? loan.getBorrowerEntity().getEntityId() : null)
                .borrowerEntityName(loan.getBorrowerEntity() != null ? loan.getBorrowerEntity().getEntityName() : null)
                .borrowerAccountId(loan.getBorrowerAccount() != null ? loan.getBorrowerAccount().getAccountId() : null)
                .loanAmount(loan.getLoanAmount())
                .currency(loan.getCurrency())
                .interestRate(loan.getInterestRate())
                .valueDate(loan.getValueDate())
                .maturityDate(loan.getMaturityDate())
                .outstandingBalance(loan.getOutstandingBalance())
                .totalRepaid(loan.getTotalRepaid())
                .makerUserId(maker != null ? maker.getUserId() : null)
                .makerUserName(maker != null ? maker.getName() : null)
                .checkerUserId(checker != null ? checker.getUserId() : null)
                .checkerUserName(checker != null ? checker.getName() : null)
                .status(loan.getStatus())
                .totalAccruedInterest(totalAccrued)
                .totalSettledInterest(totalSettled)
                .interestAccruals(accrualResponses)
                .createdAt(loan.getCreatedAt())
                .updatedAt(loan.getUpdatedAt())
                .build();
    }
}
