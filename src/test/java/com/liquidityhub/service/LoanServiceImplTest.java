package com.liquidityhub.service;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.dto.request.CreateLoanRequest;
import com.liquidityhub.dto.request.RepayLoanRequest;
import com.liquidityhub.entity.IntercompanyLoan;
import com.liquidityhub.entity.enums.LoanStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.mapper.InterestMapper;
import com.liquidityhub.mapper.LoanMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.IntercompanyInterestRepository;
import com.liquidityhub.repository.IntercompanyLoanRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.impl.LoanServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanServiceImplTest {

    @Mock
    private IntercompanyLoanRepository loanRepository;
    @Mock
    private IntercompanyInterestRepository interestRepository;
    @Mock
    private CorporateEntityRepository entityRepository;
    @Mock
    private BankAccountRepository accountRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private LoanMapper loanMapper;
    @Mock
    private InterestMapper interestMapper;
    @Mock
    private AuditService auditService;

    @InjectMocks
    private LoanServiceImpl loanService;

    @Test
    void createLoanRejectsSameLenderAndBorrowerEntity() {
        CreateLoanRequest request = new CreateLoanRequest();
        request.setLenderEntityId(1L);
        request.setLenderAccountId(10L);
        request.setBorrowerEntityId(1L);
        request.setBorrowerAccountId(11L);
        request.setLoanAmount(new BigDecimal("500000.0000"));
        request.setCurrency("USD");
        request.setInterestRate(new BigDecimal("4.0000"));
        request.setValueDate(LocalDate.of(2026, 1, 1));
        request.setMaturityDate(LocalDate.of(2026, 12, 31));

        assertThrows(BusinessRuleViolationException.class,
                () -> loanService.createLoan(request));
    }

    @Test
    void repayRejectsAmountExceedingOutstanding() {
        IntercompanyLoan loan = IntercompanyLoan.builder()
                .loanId(1L)
                .status(LoanStatus.ACTIVE)
                .outstandingBalance(new BigDecimal("100.0000"))
                .totalRepaid(BigDecimal.ZERO)
                .build();
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        RepayLoanRequest request = new RepayLoanRequest();
        request.setAmount(new BigDecimal("200.0000"));

        assertThrows(BusinessRuleViolationException.class,
                () -> loanService.repayLoan(1L, request));
    }
}
