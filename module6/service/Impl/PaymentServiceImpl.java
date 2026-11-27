package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.CreatePaymentRequest;
import com.liquidityhub.dto.request.RejectPaymentRequest;
import com.liquidityhub.dto.response.PaymentResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.DailyPosition;
import com.liquidityhub.entity.PaymentInstruction;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.AccountStatus;
import com.liquidityhub.entity.enums.NotificationCategory;
import com.liquidityhub.entity.enums.NotificationPriority;
import com.liquidityhub.entity.enums.PaymentStatus;
import com.liquidityhub.entity.enums.PositionStatus;
import com.liquidityhub.entity.enums.UserRole;
import com.liquidityhub.exception.AccountFrozenException;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.InvalidStatusTransitionException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.exception.UnauthorizedOperationException;
import com.liquidityhub.mapper.PaymentMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.DailyPositionRepository;
import com.liquidityhub.repository.PaymentInstructionRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.security.EntityAccessGuard;
import com.liquidityhub.service.NotificationPublisher;
import com.liquidityhub.service.PaymentService;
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
import java.time.LocalDate;
import java.util.Set;

/**
 * Payment instruction management implementing the
 * PENDING -> AUTHORISED -> EXECUTED state machine with REJECTED and CANCELLED
 * branches. Execution debits the paying account's daily position.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final String PAYMENT_TYPE = "PAYMENT";
    private static final int REFERENCE_WIDTH = 6;
    private static final Set<String> VALID_METHODS =
            Set.of("WIRE", "ACH", "SEPA", "INTERNAL", "BOOK_TRANSFER");

    private final PaymentInstructionRepository paymentRepository;
    private final CorporateEntityRepository entityRepository;
    private final BankAccountRepository accountRepository;
    private final DailyPositionRepository positionRepository;
    private final UserRepository userRepository;
    private final PaymentMapper paymentMapper;
    private final AuditService auditService;
    private final NotificationPublisher notificationPublisher;

    @Override
    @Transactional
    public PaymentResponse createPayment(CreatePaymentRequest request) {
        String method = request.getPaymentMethod().toUpperCase();
        if (!VALID_METHODS.contains(method)) {
            throw new BusinessRuleViolationException("Payment method must be one of " + VALID_METHODS);
        }

        EntityAccessGuard.assertCanAccessEntity(request.getPayingEntityId());
        CorporateEntity initiatingEntity = findEntity(request.getInitiatingEntityId());
        CorporateEntity payingEntity = findEntity(request.getPayingEntityId());
        BankAccount payingAccount = accountRepository.findById(request.getPayingAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "BankAccount", "id", request.getPayingAccountId()));
        User maker = currentUser();

        String reference = ReferenceGenerator.generate(
                "PAY", LocalDate.now(), paymentRepository.count() + 1, REFERENCE_WIDTH);

        PaymentInstruction payment = PaymentInstruction.builder()
                .instructionReference(reference)
                .initiatingEntity(initiatingEntity)
                .payingAccount(payingAccount)
                .payingEntity(payingEntity)
                .beneficiaryName(request.getBeneficiaryName())
                .beneficiaryAccountRef(request.getBeneficiaryAccountRef())
                .amount(MoneyUtil.scaled(request.getAmount()))
                .currency(request.getCurrency())
                .paymentDate(request.getPaymentDate())
                .purpose(request.getPurpose())
                .paymentMethod(method)
                .makerUser(maker)
                .status(PaymentStatus.PENDING)
                .build();

        PaymentInstruction saved = paymentRepository.save(payment);
        log.info("Payment {} created by maker {}", saved.getInstructionReference(), maker.getEmail());
        recordAudit(AuditAction.PAYMENT_CREATED, saved.getInstructionId());
        notificationPublisher.notifyUser(maker.getUserId(),
                "Payment created",
                "Payment " + saved.getInstructionReference() + " for " + saved.getAmount() + " "
                        + saved.getCurrency() + " is pending authorisation.",
                NotificationCategory.PAYMENT, NotificationPriority.MEDIUM);
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PaymentResponse authorisePayment(Long instructionId) {
        PaymentInstruction payment = findPaymentOrThrow(instructionId);
        requireStatus(payment, PaymentStatus.PENDING, PaymentStatus.AUTHORISED);

        User checker = currentUser();
        MakerCheckerValidator.validate(payment.getMakerUser().getUserId(), checker.getUserId());

        payment.setAuthorisedBy(checker);
        payment.setStatus(PaymentStatus.AUTHORISED);
        PaymentInstruction saved = paymentRepository.save(payment);
        log.info("Payment {} authorised by {}", saved.getInstructionReference(), checker.getEmail());
        recordAudit(AuditAction.PAYMENT_APPROVED, saved.getInstructionId());
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PaymentResponse rejectPayment(Long instructionId, RejectPaymentRequest request) {
        PaymentInstruction payment = findPaymentOrThrow(instructionId);
        requireStatus(payment, PaymentStatus.PENDING, PaymentStatus.REJECTED);

        User checker = currentUser();
        MakerCheckerValidator.validate(payment.getMakerUser().getUserId(), checker.getUserId());

        payment.setRejectionReason(request.getRejectionReason());
        payment.setAuthorisedBy(checker);
        payment.setStatus(PaymentStatus.REJECTED);
        PaymentInstruction saved = paymentRepository.save(payment);
        log.info("Payment {} rejected by {}", saved.getInstructionReference(), checker.getEmail());
        recordAudit(AuditAction.PAYMENT_REJECTED, saved.getInstructionId());
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PaymentResponse executePayment(Long instructionId) {
        PaymentInstruction payment = findPaymentOrThrow(instructionId);
        requireStatus(payment, PaymentStatus.AUTHORISED, PaymentStatus.EXECUTED);

        BankAccount payingAccount = payment.getPayingAccount();
        if (payingAccount.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountFrozenException(
                    "Cannot execute a payment from a non-active account");
        }

        applyDebitToPosition(payingAccount, payment.getPaymentDate(), payment.getAmount());

        User executor = currentUser();
        payment.setExecutedBy(executor);
        payment.setStatus(PaymentStatus.EXECUTED);
        PaymentInstruction saved = paymentRepository.save(payment);
        log.info("Payment {} executed by {} (amount {} debited from account {})",
                saved.getInstructionReference(), executor.getEmail(),
                saved.getAmount(), payingAccount.getAccountId());
        recordAudit(AuditAction.PAYMENT_EXECUTED, saved.getInstructionId());
        notificationPublisher.notifyUser(payment.getMakerUser().getUserId(),
                "Payment executed",
                "Payment " + saved.getInstructionReference() + " for " + saved.getAmount() + " "
                        + saved.getCurrency() + " has been executed.",
                NotificationCategory.PAYMENT, NotificationPriority.HIGH);
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PaymentResponse cancelPayment(Long instructionId) {
        PaymentInstruction payment = findPaymentOrThrow(instructionId);
        User currentUser = currentUser();

        switch (payment.getStatus()) {
            case PENDING -> {
                if (!payment.getMakerUser().getUserId().equals(currentUser.getUserId())) {
                    throw new UnauthorizedOperationException(
                            "Only the maker may cancel a pending payment");
                }
            }
            case AUTHORISED -> {
                UserRole role = currentUser.getRole();
                if (role != UserRole.TREASURY_MANAGER && role != UserRole.TREASURY_ADMIN) {
                    throw new UnauthorizedOperationException(
                            "Only a treasury manager may cancel an authorised payment");
                }
            }
            default -> throw new InvalidStatusTransitionException(
                    "Payment", payment.getStatus().name(), PaymentStatus.CANCELLED.name());
        }

        payment.setStatus(PaymentStatus.CANCELLED);
        PaymentInstruction saved = paymentRepository.save(payment);
        log.info("Payment {} cancelled by {}", saved.getInstructionReference(), currentUser.getEmail());
        recordAudit(AuditAction.PAYMENT_CANCELLED, saved.getInstructionId());
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> getAllPayments(Pageable pageable) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        Page<PaymentInstruction> payments = (scopedEntityId == null)
                ? paymentRepository.findAll(pageable)
                : paymentRepository.findByPayingEntity_EntityId(scopedEntityId, pageable);
        return payments.map(paymentMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long instructionId) {
        PaymentInstruction payment = findPaymentOrThrow(instructionId);
        EntityAccessGuard.assertCanAccessEntity(payment.getPayingEntity().getEntityId());
        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> getPendingApproval(Pageable pageable) {
        return paymentRepository.findByStatus(PaymentStatus.PENDING, pageable)
                .map(paymentMapper::toResponse);
    }

    private void applyDebitToPosition(BankAccount account, LocalDate date, BigDecimal amount) {
        DailyPosition position = positionRepository
                .findByAccount_AccountIdAndPositionDate(account.getAccountId(), date)
                .orElseGet(() -> DailyPosition.builder()
                        .account(account)
                        .entity(account.getEntity())
                        .positionDate(date)
                        .currency(account.getCurrency())
                        .openingBalance(BigDecimal.ZERO)
                        .totalCredits(BigDecimal.ZERO)
                        .totalDebits(BigDecimal.ZERO)
                        .closingBalance(BigDecimal.ZERO)
                        .status(PositionStatus.PROVISIONAL)
                        .build());

        if (position.getStatus() == PositionStatus.CONFIRMED) {
            throw new BusinessRuleViolationException(
                    "Cannot execute a payment against a confirmed position for " + date);
        }

        position.setTotalDebits(MoneyUtil.scaled(position.getTotalDebits().add(amount)));
        BigDecimal closing = position.getOpeningBalance()
                .add(position.getTotalCredits())
                .subtract(position.getTotalDebits());
        position.setClosingBalance(MoneyUtil.scaled(closing));
        positionRepository.save(position);
    }

    private void requireStatus(PaymentInstruction payment, PaymentStatus required, PaymentStatus target) {
        if (payment.getStatus() != required) {
            throw new InvalidStatusTransitionException(
                    "Payment", payment.getStatus().name(), target.name());
        }
    }

    private CorporateEntity findEntity(Long entityId) {
        return entityRepository.findById(entityId)
                .orElseThrow(() -> new ResourceNotFoundException("CorporateEntity", "id", entityId));
    }

    private PaymentInstruction findPaymentOrThrow(Long instructionId) {
        return paymentRepository.findById(instructionId)
                .orElseThrow(() -> new ResourceNotFoundException("PaymentInstruction", "id", instructionId));
    }

    private User currentUser() {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        return userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", currentUserId));
    }

    private void recordAudit(String action, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, PAYMENT_TYPE, recordId, SecurityUtil.getClientIp());
    }
}
