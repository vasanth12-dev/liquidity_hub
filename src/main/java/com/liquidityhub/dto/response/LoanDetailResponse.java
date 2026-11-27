package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.LoanStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Detailed projection of an {@code IntercompanyLoan} including its interest
 * accrual schedule and aggregate accrued/settled totals.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanDetailResponse {

    private Long loanId;
    private String loanReference;
    private Long lenderEntityId;
    private String lenderEntityName;
    private Long lenderAccountId;
    private Long borrowerEntityId;
    private String borrowerEntityName;
    private Long borrowerAccountId;
    private BigDecimal loanAmount;
    private String currency;
    private BigDecimal interestRate;
    private LocalDate valueDate;
    private LocalDate maturityDate;
    private BigDecimal outstandingBalance;
    private BigDecimal totalRepaid;
    private Long makerUserId;
    private String makerUserName;
    private Long checkerUserId;
    private String checkerUserName;
    private LoanStatus status;
    private BigDecimal totalAccruedInterest;
    private BigDecimal totalSettledInterest;
    private List<InterestResponse> interestAccruals;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
