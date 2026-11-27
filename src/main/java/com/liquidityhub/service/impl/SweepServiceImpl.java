package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.response.SweepResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.DailyPosition;
import com.liquidityhub.entity.PoolMembership;
import com.liquidityhub.entity.PoolStructure;
import com.liquidityhub.entity.SweepExecution;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.MembershipStatus;
import com.liquidityhub.entity.enums.NotificationCategory;
import com.liquidityhub.entity.enums.NotificationPriority;
import com.liquidityhub.entity.enums.PoolStatus;
import com.liquidityhub.entity.enums.PoolType;
import com.liquidityhub.entity.enums.PositionStatus;
import com.liquidityhub.entity.enums.SweepDirection;
import com.liquidityhub.entity.enums.SweepStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.SweepMapper;
import com.liquidityhub.repository.DailyPositionRepository;
import com.liquidityhub.repository.PoolMembershipRepository;
import com.liquidityhub.repository.PoolStructureRepository;
import com.liquidityhub.repository.SweepExecutionRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.NotificationPublisher;
import com.liquidityhub.service.SweepService;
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
import java.util.List;

/**
 * Executes pool sweeps. For each active member the current day's position is
 * compared against its target and minimum balances and funds are moved to or
 * from the pool header account, with both daily positions adjusted in step.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SweepServiceImpl implements SweepService {

    private static final String SWEEP_TYPE = "SWEEP";

    private final PoolStructureRepository poolRepository;
    private final PoolMembershipRepository membershipRepository;
    private final SweepExecutionRepository sweepRepository;
    private final DailyPositionRepository positionRepository;
    private final UserRepository userRepository;
    private final SweepMapper sweepMapper;
    private final AuditService auditService;
    private final NotificationPublisher notificationPublisher;

    @Override
    @Transactional
    public SweepResponse executeSweep(Long poolId) {
        PoolStructure pool = poolRepository.findById(poolId)
                .orElseThrow(() -> new ResourceNotFoundException("PoolStructure", "id", poolId));

        if (pool.getStatus() != PoolStatus.ACTIVE) {
            throw new BusinessRuleViolationException("Cannot sweep a suspended pool");
        }
        if (pool.getPoolType() == PoolType.NOTIONAL) {
            throw new BusinessRuleViolationException(
                    "Notional pools do not perform physical sweeps");
        }

        LocalDate executionDate = LocalDate.now();
        List<PoolMembership> activeMembers =
                membershipRepository.findByPool_PoolIdAndStatus(poolId, MembershipStatus.ACTIVE);

        DailyPosition headerPosition = getOrCreatePosition(pool.getHeaderAccount(), executionDate);

        BigDecimal totalSwept = BigDecimal.ZERO;
        int membersSwept = 0;
        int processedCount = 0;

        for (PoolMembership member : activeMembers) {
            DailyPosition memberPosition = positionRepository
                    .findByAccount_AccountIdAndPositionDate(
                            member.getMemberAccount().getAccountId(), executionDate)
                    .orElse(null);

            if (memberPosition == null || memberPosition.getStatus() == PositionStatus.CONFIRMED) {
                log.warn("Skipping member account {} in sweep of pool {}: no modifiable position for {}",
                        member.getMemberAccount().getAccountId(), poolId, executionDate);
                continue;
            }

            processedCount++;
            BigDecimal moved = applyBalancing(member, memberPosition, headerPosition);
            if (moved.signum() > 0) {
                totalSwept = totalSwept.add(moved);
                membersSwept++;
            }
            positionRepository.save(memberPosition);
        }

        positionRepository.save(headerPosition);

        SweepStatus status = resolveStatus(activeMembers.size(), processedCount);

        SweepExecution execution = SweepExecution.builder()
                .pool(pool)
                .executionDate(executionDate)
                .totalSweepAmount(MoneyUtil.scaled(totalSwept))
                .membersSwept(membersSwept)
                .headerBalanceAfter(headerPosition.getClosingBalance())
                .triggeredByUser(resolveCurrentUser())
                .status(status)
                .build();

        SweepExecution saved = sweepRepository.save(execution);
        log.info("Sweep executed for pool {} on {}: status={} membersSwept={} total={}",
                poolId, executionDate, status, membersSwept, saved.getTotalSweepAmount());
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                AuditAction.SWEEP_EXECUTED, SWEEP_TYPE, saved.getSweepId(), SecurityUtil.getClientIp());
        notificationPublisher.notifyUser(SecurityUtil.getCurrentUserId(),
                "Sweep executed",
                "Sweep for pool '" + pool.getPoolName() + "' completed: " + saved.getTotalSweepAmount()
                        + " " + pool.getCurrency() + " swept across " + membersSwept + " member account(s).",
                NotificationCategory.SWEEP, NotificationPriority.MEDIUM);
        return sweepMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SweepResponse> getSweeps(Long poolId, Pageable pageable) {
        if (!poolRepository.existsById(poolId)) {
            throw new ResourceNotFoundException("PoolStructure", "id", poolId);
        }
        return sweepRepository.findByPool_PoolId(poolId, pageable).map(sweepMapper::toResponse);
    }

    /**
     * Applies the member's balancing rule against the header and returns the
     * amount moved (zero if no action was required).
     */
    private BigDecimal applyBalancing(PoolMembership member, DailyPosition memberPosition,
                                      DailyPosition headerPosition) {
        BigDecimal balance = memberPosition.getClosingBalance();
        SweepDirection direction = member.getSweepDirection();
        BigDecimal target = member.getTargetBalance();
        BigDecimal minimum = member.getMinimumBalance();

        boolean sweepAllowed = direction == SweepDirection.AUTO_SWEEP || direction == SweepDirection.BOTH;
        boolean topUpAllowed = direction == SweepDirection.AUTO_TOP_UP || direction == SweepDirection.BOTH;

        if (sweepAllowed && balance.compareTo(target) > 0) {
            BigDecimal amount = balance.subtract(target);
            debit(memberPosition, amount);
            credit(headerPosition, amount);
            return amount;
        }
        if (topUpAllowed && balance.compareTo(minimum) < 0) {
            BigDecimal amount = target.subtract(balance);
            debit(headerPosition, amount);
            credit(memberPosition, amount);
            return amount;
        }
        return BigDecimal.ZERO;
    }

    private void debit(DailyPosition position, BigDecimal amount) {
        position.setTotalDebits(MoneyUtil.scaled(position.getTotalDebits().add(amount)));
        recomputeClosing(position);
    }

    private void credit(DailyPosition position, BigDecimal amount) {
        position.setTotalCredits(MoneyUtil.scaled(position.getTotalCredits().add(amount)));
        recomputeClosing(position);
    }

    private void recomputeClosing(DailyPosition position) {
        BigDecimal closing = position.getOpeningBalance()
                .add(position.getTotalCredits())
                .subtract(position.getTotalDebits());
        position.setClosingBalance(MoneyUtil.scaled(closing));
    }

    private DailyPosition getOrCreatePosition(BankAccount account, LocalDate date) {
        return positionRepository.findByAccount_AccountIdAndPositionDate(account.getAccountId(), date)
                .orElseGet(() -> positionRepository.save(DailyPosition.builder()
                        .account(account)
                        .entity(account.getEntity())
                        .positionDate(date)
                        .currency(account.getCurrency())
                        .openingBalance(BigDecimal.ZERO)
                        .totalCredits(BigDecimal.ZERO)
                        .totalDebits(BigDecimal.ZERO)
                        .closingBalance(BigDecimal.ZERO)
                        .status(PositionStatus.PROVISIONAL)
                        .build()));
    }

    private SweepStatus resolveStatus(int activeMemberCount, int processedCount) {
        if (activeMemberCount == 0) {
            return SweepStatus.EXECUTED;
        }
        if (processedCount == 0) {
            return SweepStatus.FAILED;
        }
        return processedCount < activeMemberCount
                ? SweepStatus.PARTIALLY_EXECUTED
                : SweepStatus.EXECUTED;
    }

    private User resolveCurrentUser() {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        if (currentUserId == null) {
            return null;
        }
        return userRepository.findById(currentUserId).orElse(null);
    }
}
