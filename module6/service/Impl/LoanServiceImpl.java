package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AppConstants;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.AccrueInterestRequest;
import com.liquidityhub.dto.request.CreateLoanRequest;
import com.liquidityhub.dto.request.RepayLoanRequest;
import com.liquidityhub.dto.request.SettleInterestRequest;
import com.liquidityhub.dto.response.InterestResponse;
import com.liquidityhub.dto.response.LoanDetailResponse;
import com.liquidityhub.dto.response.LoanResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.IntercompanyInterest;
import com.liquidityhub.entity.IntercompanyLoan;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.InterestStatus;
import com.liquidityhub.entity.enums.LoanStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.DuplicateResourceException;
import com.liquidityhub.exception.InvalidStatusTransitionException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.exception.UnauthorizedOperationException;
import com.liquidityhub.mapper.InterestMapper;
import com.liquidityhub.mapper.LoanMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.IntercompanyInterestRepository;
import com.liquidityhub.repository.IntercompanyLoanRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.security.EntityAccessGuard;
import com.liquidityhub.service.LoanService;
import com.liquidityhub.util.MoneyUtil;
import com.liquidityhub.util.ReferenceGenerator;
import com.liquidityhub.util.SecurityUtil;
import com.liquidityhub.validator.MakerCheckerValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Intercompany loan and interest management with maker-checker, repayment
 * tracking and monthly interest accrual / settlement.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoanServiceImpl implements LoanService {

    private static final String LOAN_TYPE = "IC_LOAN";
    private static final String INTEREST_TYPE = "IC_INTEREST";
    private static final int REFERENCE_WIDTH = 4;

    private final IntercompanyLoanRepository loanRepository;
    private final IntercompanyInterestRepository interestRepository;
    private final CorporateEntityRepository entityRepository;
    private final BankAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final LoanMapper loanMapper;
    private final InterestMapper interestMapper;
    private final AuditService auditService;

    @Override
    @Transactional
    public LoanResponse createLoan(CreateLoanRequest request) {
        if (request.getLenderEntityId().equals(request.getBorrowerEntityId())) {
            throw new BusinessRuleViolationException("Lender and borrower entities must be different");
        }
        if (!request.getMaturityDate().isAfter(request.getValueDate())) {
            throw new BusinessRuleViolationException("Maturity date must be after the value date");
        }
        assertLoanEntityAccess(request.getLenderEntityId(), request.getBorrowerEntityId());

        CorporateEntity lenderEntity = findEntity(request.getLenderEntityId());
        CorporateEntity borrowerEntity = findEntity(request.getBorrowerEntityId());
        BankAccount lenderAccount = findAccount(request.getLenderAccountId());
        BankAccount borrowerAccount = findAccount(request.getBorrowerAccountId());
        User maker = currentUser();

        BigDecimal principal = MoneyUtil.scaled(request.getLoanAmount());
        String reference = ReferenceGenerator.generate(
                "ICL", LocalDate.now(), loanRepository.count() + 1, REFERENCE_WIDTH);

        IntercompanyLoan loan = IntercompanyLoan.builder()
                .loanReference(reference)
                .lenderEntity(lenderEntity)
                .lenderAccount(lenderAccount)
                .borrowerEntity(borrowerEntity)
                .borrowerAccount(borrowerAccount)
                .loanAmount(principal)
                .currency(request.getCurrency())
                .interestRate(request.getInterestRate())
                .valueDate(request.getValueDate())
                .maturityDate(request.getMaturityDate())
                .outstandingBalance(principal)
                .totalRepaid(BigDecimal.ZERO)
                .makerUser(maker)
                .status(LoanStatus.PENDING_APPROVAL)
                .build();

        IntercompanyLoan saved = loanRepository.save(loan);
        log.info("IC loan {} created by maker {}", saved.getLoanReference(), maker.getEmail());
        recordAudit(AuditAction.LOAN_CREATED, LOAN_TYPE, saved.getLoanId());
        return loanMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<LoanResponse> getAllLoans(Pageable pageable) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        Page<IntercompanyLoan> loans = (scopedEntityId == null)
                ? loanRepository.findAll(pageable)
                : loanRepository.findByLenderEntity_EntityIdOrBorrowerEntity_EntityId(
                        scopedEntityId, scopedEntityId, pageable);
        return loans.map(loanMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public LoanDetailResponse getLoanById(Long loanId) {
        IntercompanyLoan loan = findLoanOrThrow(loanId);
        assertLoanEntityAccess(loan.getLenderEntity().getEntityId(),
                loan.getBorrowerEntity().getEntityId());
        return loanMapper.toDetailResponse(loan, interestRepository.findByLoan_LoanId(loanId));
    }

    @Override
    @Transactional
    public LoanResponse approveLoan(Long loanId) {
        IntercompanyLoan loan = findLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.PENDING_APPROVAL) {
            throw new InvalidStatusTransitionException(
                    "IntercompanyLoan", loan.getStatus().name(), LoanStatus.ACTIVE.name());
        }

        User checker = currentUser();
        MakerCheckerValidator.validate(loan.getMakerUser().getUserId(), checker.getUserId());

        loan.setCheckerUser(checker);
        loan.setStatus(LoanStatus.ACTIVE);
        IntercompanyLoan saved = loanRepository.save(loan);
        log.info("IC loan {} approved by checker {}", saved.getLoanReference(), checker.getEmail());
        recordAudit(AuditAction.LOAN_APPROVED, LOAN_TYPE, saved.getLoanId());
        return loanMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public LoanResponse repayLoan(Long loanId, RepayLoanRequest request) {
        IntercompanyLoan loan = findLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.ACTIVE && loan.getStatus() != LoanStatus.PARTIALLY_REPAID) {
            throw new BusinessRuleViolationException(
                    "Only an active or partially repaid loan can receive repayments");
        }

        BigDecimal amount = MoneyUtil.scaled(request.getAmount());
        if (amount.compareTo(loan.getOutstandingBalance()) > 0) {
            throw new BusinessRuleViolationException(
                    "Repayment amount exceeds the outstanding balance");
        }

        loan.setOutstandingBalance(MoneyUtil.scaled(loan.getOutstandingBalance().subtract(amount)));
        loan.setTotalRepaid(MoneyUtil.scaled(loan.getTotalRepaid().add(amount)));
        loan.setStatus(loan.getOutstandingBalance().signum() == 0
                ? LoanStatus.REPAID
                : LoanStatus.PARTIALLY_REPAID);

        IntercompanyLoan saved = loanRepository.save(loan);
        log.info("IC loan {} repayment of {} recorded by {} (outstanding {})",
                saved.getLoanReference(), amount, SecurityUtil.getCurrentUserEmail(),
                saved.getOutstandingBalance());
        recordAudit(AuditAction.LOAN_REPAYMENT, LOAN_TYPE, saved.getLoanId());
        return loanMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public InterestResponse accrueInterest(Long loanId, AccrueInterestRequest request) {
        IntercompanyLoan loan = findLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.ACTIVE && loan.getStatus() != LoanStatus.PARTIALLY_REPAID) {
            throw new BusinessRuleViolationException(
                    "Interest can only be accrued on an active or partially repaid loan");
        }
        if (interestRepository.existsByLoan_LoanIdAndAccrualPeriod(loanId, request.getAccrualPeriod())) {
            throw new DuplicateResourceException(
                    "IntercompanyInterest", "period", request.getAccrualPeriod());
        }

        int daysInMonth = YearMonth.parse(request.getAccrualPeriod()).lengthOfMonth();
        BigDecimal accrued = computeMonthlyInterest(
                loan.getOutstandingBalance(), loan.getInterestRate(), daysInMonth);

        IntercompanyInterest interest = IntercompanyInterest.builder()
                .loan(loan)
                .accrualPeriod(request.getAccrualPeriod())
                .accruedAmount(accrued)
                .settledAmount(BigDecimal.ZERO)
                .status(InterestStatus.ACCRUED)
                .build();

        IntercompanyInterest saved = interestRepository.save(interest);
        log.info("Interest accrued for loan {} period {}: {}",
                loan.getLoanReference(), request.getAccrualPeriod(), accrued);
        recordAudit(AuditAction.INTEREST_ACCRUED, INTEREST_TYPE, saved.getInterestId());
        return interestMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InterestResponse> getInterest(Long loanId, Pageable pageable) {
        if (!loanRepository.existsById(loanId)) {
            throw new ResourceNotFoundException("IntercompanyLoan", "id", loanId);
        }
        return interestRepository.findByLoan_LoanId(loanId, pageable).map(interestMapper::toResponse);
    }

    @Override
    @Transactional
    public InterestResponse settleInterest(Long interestId, SettleInterestRequest request) {
        IntercompanyInterest interest = interestRepository.findById(interestId)
                .orElseThrow(() -> new ResourceNotFoundException("IntercompanyInterest", "id", interestId));
        if (interest.getStatus() == InterestStatus.SETTLED) {
            throw new BusinessRuleViolationException("Interest accrual is already fully settled");
        }

        BigDecimal amount = MoneyUtil.scaled(request.getSettlementAmount());
        BigDecimal remaining = interest.getAccruedAmount().subtract(interest.getSettledAmount());
        if (amount.compareTo(remaining) > 0) {
            throw new BusinessRuleViolationException(
                    "Settlement amount exceeds the unsettled accrued interest");
        }

        BigDecimal newSettled = MoneyUtil.scaled(interest.getSettledAmount().add(amount));
        interest.setSettledAmount(newSettled);
        if (newSettled.compareTo(interest.getAccruedAmount()) >= 0) {
            interest.setStatus(InterestStatus.SETTLED);
            interest.setSettlementDate(LocalDate.now());
        }

        IntercompanyInterest saved = interestRepository.save(interest);
        log.info("Interest {} settled by {} (settled {} of {})",
                interestId, SecurityUtil.getCurrentUserEmail(),
                saved.getSettledAmount(), saved.getAccruedAmount());
        recordAudit(AuditAction.INTEREST_SETTLED, INTEREST_TYPE, saved.getInterestId());
        return interestMapper.toResponse(saved);
    }

    private BigDecimal computeMonthlyInterest(BigDecimal outstanding, BigDecimal ratePercent, int daysInMonth) {
        BigDecimal divisor = BigDecimal.valueOf(100L * AppConstants.DAYS_IN_YEAR_365);
        return outstanding
                .multiply(ratePercent)
                .multiply(BigDecimal.valueOf(daysInMonth))
                .divide(divisor, AppConstants.MONETARY_SCALE, RoundingMode.HALF_UP);
    }

    private void assertLoanEntityAccess(Long lenderEntityId, Long borrowerEntityId) {
        if (EntityAccessGuard.isGroupLevel()) {
            return;
        }
        Long ownEntityId = SecurityUtil.getCurrentUserEntityId();
        if (ownEntityId == null
                || (!ownEntityId.equals(lenderEntityId) && !ownEntityId.equals(borrowerEntityId))) {
            throw new UnauthorizedOperationException(
                    "You are not permitted to access loans outside your own entity");
        }
    }

    private CorporateEntity findEntity(Long entityId) {
        return entityRepository.findById(entityId)
                .orElseThrow(() -> new ResourceNotFoundException("CorporateEntity", "id", entityId));
    }

    private BankAccount findAccount(Long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("BankAccount", "id", accountId));
    }

    private IntercompanyLoan findLoanOrThrow(Long loanId) {
        return loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("IntercompanyLoan", "id", loanId));
    }

    private User currentUser() {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        return userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", currentUserId));
    }

    private void recordAudit(String action, String entityType, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, entityType, recordId, SecurityUtil.getClientIp());
    }
}
