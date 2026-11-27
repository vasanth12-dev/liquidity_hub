package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.CreateAccountRequest;
import com.liquidityhub.dto.request.CreateSignatoryRequest;
import com.liquidityhub.dto.request.UpdateAccountRequest;
import com.liquidityhub.dto.response.AccountResponse;
import com.liquidityhub.dto.response.SignatoryResponse;
import com.liquidityhub.entity.AccountSignatory;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.AccountStatus;
import com.liquidityhub.entity.enums.SignatoryStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.DuplicateResourceException;
import com.liquidityhub.exception.InvalidStatusTransitionException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.AccountMapper;
import com.liquidityhub.mapper.SignatoryMapper;
import com.liquidityhub.repository.AccountSignatoryRepository;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.security.EntityAccessGuard;
import com.liquidityhub.service.AccountService;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Bank account administration and signatory mandate management, including
 * account lifecycle (freeze / close) state transitions.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private static final String ACCOUNT_TYPE = "ACCOUNT";
    private static final String SIGNATORY_TYPE = "SIGNATORY";

    private final BankAccountRepository accountRepository;
    private final AccountSignatoryRepository signatoryRepository;
    private final CorporateEntityRepository entityRepository;
    private final UserRepository userRepository;
    private final AccountMapper accountMapper;
    private final SignatoryMapper signatoryMapper;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public Page<AccountResponse> getAllAccounts(Pageable pageable) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        Page<BankAccount> accounts = (scopedEntityId == null)
                ? accountRepository.findAll(pageable)
                : accountRepository.findByEntity_EntityId(scopedEntityId, pageable);
        return accounts.map(accountMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponse getAccountById(Long accountId) {
        BankAccount account = findAccountOrThrow(accountId);
        EntityAccessGuard.assertCanAccessEntity(account.getEntity().getEntityId());
        return accountMapper.toResponse(account);
    }

    @Override
    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        if (accountRepository.existsByAccountNumberAndCurrency(
                request.getAccountNumber(), request.getCurrency())) {
            log.warn("Account creation rejected: duplicate {} / {}",
                    request.getAccountNumber(), request.getCurrency());
            throw new DuplicateResourceException(
                    "BankAccount", "accountNumber/currency",
                    request.getAccountNumber() + "/" + request.getCurrency());
        }

        CorporateEntity entity = entityRepository.findById(request.getEntityId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CorporateEntity", "id", request.getEntityId()));

        BankAccount account = BankAccount.builder()
                .entity(entity)
                .bankName(request.getBankName())
                .branchName(request.getBranchName())
                .accountNumber(request.getAccountNumber())
                .iban(request.getIban())
                .currency(request.getCurrency())
                .accountType(request.getAccountType())
                .purpose(request.getPurpose())
                .status(AccountStatus.ACTIVE)
                .build();

        BankAccount saved = accountRepository.save(account);
        log.info("Bank account created: {} (id={})", saved.getAccountNumber(), saved.getAccountId());
        recordAudit(AuditAction.ACCOUNT_CREATED, ACCOUNT_TYPE, saved.getAccountId());
        return accountMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public AccountResponse updateAccount(Long accountId, UpdateAccountRequest request) {
        BankAccount account = findAccountOrThrow(accountId);
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new BusinessRuleViolationException("A closed account cannot be updated");
        }

        account.setBankName(request.getBankName());
        account.setBranchName(request.getBranchName());
        account.setIban(request.getIban());
        account.setAccountType(request.getAccountType());
        account.setPurpose(request.getPurpose());

        BankAccount saved = accountRepository.save(account);
        log.info("Bank account {} updated by {}", accountId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.ACCOUNT_UPDATED, ACCOUNT_TYPE, saved.getAccountId());
        return accountMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void freezeAccount(Long accountId) {
        BankAccount account = findAccountOrThrow(accountId);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidStatusTransitionException(
                    "Account", account.getStatus().name(), AccountStatus.FROZEN.name());
        }
        account.setStatus(AccountStatus.FROZEN);
        accountRepository.save(account);
        log.info("Bank account {} frozen by {}", accountId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.ACCOUNT_FROZEN, ACCOUNT_TYPE, accountId);
    }

    @Override
    @Transactional
    public void closeAccount(Long accountId) {
        BankAccount account = findAccountOrThrow(accountId);
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new InvalidStatusTransitionException(
                    "Account", account.getStatus().name(), AccountStatus.CLOSED.name());
        }
        account.setStatus(AccountStatus.CLOSED);
        accountRepository.save(account);
        log.info("Bank account {} closed by {}", accountId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.ACCOUNT_CLOSED, ACCOUNT_TYPE, accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SignatoryResponse> getSignatories(Long accountId) {
        findAccountOrThrow(accountId);
        return signatoryRepository.findByAccount_AccountId(accountId).stream()
                .map(signatoryMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public SignatoryResponse addSignatory(Long accountId, CreateSignatoryRequest request) {
        BankAccount account = findAccountOrThrow(accountId);
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new BusinessRuleViolationException("Cannot add a signatory to a closed account");
        }

        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        AccountSignatory signatory = AccountSignatory.builder()
                .account(account)
                .user(user)
                .authorisationLevel(request.getAuthorisationLevel())
                .effectiveDate(request.getEffectiveDate())
                .status(SignatoryStatus.ACTIVE)
                .build();

        AccountSignatory saved = signatoryRepository.save(signatory);
        log.info("Signatory {} added to account {} by {}",
                user.getUserId(), accountId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.SIGNATORY_ADDED, SIGNATORY_TYPE, saved.getSignatoryId());
        return signatoryMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void revokeSignatory(Long signatoryId) {
        AccountSignatory signatory = signatoryRepository.findById(signatoryId)
                .orElseThrow(() -> new ResourceNotFoundException("AccountSignatory", "id", signatoryId));
        if (signatory.getStatus() == SignatoryStatus.REVOKED) {
            throw new BusinessRuleViolationException("Signatory mandate is already revoked");
        }
        signatory.setStatus(SignatoryStatus.REVOKED);
        signatoryRepository.save(signatory);
        log.info("Signatory {} revoked by {}", signatoryId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.SIGNATORY_REVOKED, SIGNATORY_TYPE, signatoryId);
    }

    private BankAccount findAccountOrThrow(Long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("BankAccount", "id", accountId));
    }

    private void recordAudit(String action, String entityType, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, entityType, recordId, SecurityUtil.getClientIp());
    }
}
