package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.CreatePositionRequest;
import com.liquidityhub.dto.request.UpdatePositionRequest;
import com.liquidityhub.dto.response.PositionResponse;
import com.liquidityhub.dto.response.PositionSummaryResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.DailyPosition;
import com.liquidityhub.entity.enums.AccountStatus;
import com.liquidityhub.entity.enums.PositionStatus;
import com.liquidityhub.exception.AccountFrozenException;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.DuplicateResourceException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.PositionMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.DailyPositionRepository;
import com.liquidityhub.security.EntityAccessGuard;
import com.liquidityhub.service.PositionService;
import com.liquidityhub.util.MoneyUtil;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Daily cash position management. The closing balance is always derived
 * server-side; confirmed positions are immutable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PositionServiceImpl implements PositionService {

    private static final String POSITION_TYPE = "POSITION";

    private final DailyPositionRepository positionRepository;
    private final BankAccountRepository accountRepository;
    private final PositionMapper positionMapper;
    private final AuditService auditService;

    @Override
    @Transactional
    public PositionResponse createPosition(CreatePositionRequest request) {
        BankAccount account = accountRepository.findById(request.getAccountId())
                .orElseThrow(() -> new ResourceNotFoundException("BankAccount", "id", request.getAccountId()));
        EntityAccessGuard.assertCanAccessEntity(account.getEntity().getEntityId());

        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new AccountFrozenException("Cannot record a position for a closed account");
        }

        if (positionRepository.existsByAccount_AccountIdAndPositionDate(
                account.getAccountId(), request.getPositionDate())) {
            throw new DuplicateResourceException(
                    "DailyPosition", "account/date",
                    account.getAccountId() + "/" + request.getPositionDate());
        }

        BigDecimal opening = MoneyUtil.scaled(request.getOpeningBalance());
        BigDecimal credits = MoneyUtil.scaled(request.getTotalCredits());
        BigDecimal debits = MoneyUtil.scaled(request.getTotalDebits());

        DailyPosition position = DailyPosition.builder()
                .account(account)
                .entity(account.getEntity())
                .positionDate(request.getPositionDate())
                .currency(account.getCurrency())
                .openingBalance(opening)
                .totalCredits(credits)
                .totalDebits(debits)
                .closingBalance(computeClosing(opening, credits, debits))
                .status(PositionStatus.PROVISIONAL)
                .build();

        DailyPosition saved = positionRepository.save(position);
        log.info("Daily position created for account {} on {} (id={})",
                account.getAccountId(), request.getPositionDate(), saved.getPositionId());
        recordAudit(AuditAction.POSITION_CREATED, saved.getPositionId());
        return positionMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PositionResponse updatePosition(Long positionId, UpdatePositionRequest request) {
        DailyPosition position = findPositionOrThrow(positionId);
        if (position.getStatus() == PositionStatus.CONFIRMED) {
            throw new BusinessRuleViolationException("A confirmed position cannot be modified");
        }

        BigDecimal opening = MoneyUtil.scaled(request.getOpeningBalance());
        BigDecimal credits = MoneyUtil.scaled(request.getTotalCredits());
        BigDecimal debits = MoneyUtil.scaled(request.getTotalDebits());

        position.setOpeningBalance(opening);
        position.setTotalCredits(credits);
        position.setTotalDebits(debits);
        position.setClosingBalance(computeClosing(opening, credits, debits));

        DailyPosition saved = positionRepository.save(position);
        log.info("Daily position {} updated by {}", positionId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.POSITION_CREATED, saved.getPositionId());
        return positionMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PositionResponse confirmPosition(Long positionId) {
        DailyPosition position = findPositionOrThrow(positionId);
        if (position.getStatus() == PositionStatus.CONFIRMED) {
            throw new BusinessRuleViolationException("Position is already confirmed");
        }
        position.setStatus(PositionStatus.CONFIRMED);
        DailyPosition saved = positionRepository.save(position);
        log.info("Daily position {} confirmed by {}", positionId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.POSITION_CONFIRMED, saved.getPositionId());
        return positionMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PositionResponse> getAllPositions(Pageable pageable) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        Page<DailyPosition> positions = (scopedEntityId == null)
                ? positionRepository.findAll(pageable)
                : positionRepository.findByEntity_EntityId(scopedEntityId, pageable);
        return positions.map(positionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PositionResponse getPositionById(Long positionId) {
        DailyPosition position = findPositionOrThrow(positionId);
        EntityAccessGuard.assertCanAccessEntity(position.getEntity().getEntityId());
        return positionMapper.toResponse(position);
    }

    @Override
    @Transactional(readOnly = true)
    public PositionSummaryResponse getSummary(LocalDate date, Long entityId) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        if (scopedEntityId != null) {
            entityId = scopedEntityId;
        }
        List<DailyPosition> positions = (entityId != null)
                ? positionRepository.findByEntity_EntityIdAndPositionDate(entityId, date)
                : positionRepository.findByPositionDate(date);

        BigDecimal totalOpening = BigDecimal.ZERO;
        BigDecimal totalCredits = BigDecimal.ZERO;
        BigDecimal totalDebits = BigDecimal.ZERO;
        BigDecimal totalClosing = BigDecimal.ZERO;
        Map<String, BigDecimal> closingByCurrency = new HashMap<>();

        for (DailyPosition position : positions) {
            totalOpening = totalOpening.add(position.getOpeningBalance());
            totalCredits = totalCredits.add(position.getTotalCredits());
            totalDebits = totalDebits.add(position.getTotalDebits());
            totalClosing = totalClosing.add(position.getClosingBalance());
            closingByCurrency.merge(position.getCurrency(), position.getClosingBalance(), BigDecimal::add);
        }

        return PositionSummaryResponse.builder()
                .positionDate(date)
                .entityId(entityId)
                .totalAccounts(positions.size())
                .totalOpeningBalance(MoneyUtil.scaled(totalOpening))
                .totalCredits(MoneyUtil.scaled(totalCredits))
                .totalDebits(MoneyUtil.scaled(totalDebits))
                .totalClosingBalance(MoneyUtil.scaled(totalClosing))
                .closingBalanceByCurrency(closingByCurrency)
                .build();
    }

    private BigDecimal computeClosing(BigDecimal opening, BigDecimal credits, BigDecimal debits) {
        return MoneyUtil.scaled(opening.add(credits).subtract(debits));
    }

    private DailyPosition findPositionOrThrow(Long positionId) {
        return positionRepository.findById(positionId)
                .orElseThrow(() -> new ResourceNotFoundException("DailyPosition", "id", positionId));
    }

    private void recordAudit(String action, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, POSITION_TYPE, recordId, SecurityUtil.getClientIp());
    }
}
