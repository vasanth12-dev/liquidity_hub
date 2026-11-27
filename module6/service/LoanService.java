package com.liquidityhub.service;

import com.liquidityhub.dto.request.AccrueInterestRequest;
import com.liquidityhub.dto.request.CreateLoanRequest;
import com.liquidityhub.dto.request.RepayLoanRequest;
import com.liquidityhub.dto.request.SettleInterestRequest;
import com.liquidityhub.dto.response.InterestResponse;
import com.liquidityhub.dto.response.LoanDetailResponse;
import com.liquidityhub.dto.response.LoanResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Intercompany loan and interest operations.
 */
public interface LoanService {

    LoanResponse createLoan(CreateLoanRequest request);

    Page<LoanResponse> getAllLoans(Pageable pageable);

    LoanDetailResponse getLoanById(Long loanId);

    LoanResponse approveLoan(Long loanId);

    LoanResponse repayLoan(Long loanId, RepayLoanRequest request);

    InterestResponse accrueInterest(Long loanId, AccrueInterestRequest request);

    Page<InterestResponse> getInterest(Long loanId, Pageable pageable);

    InterestResponse settleInterest(Long interestId, SettleInterestRequest request);
}
