package com.liquidityhub.service.impl;

import com.liquidityhub.dto.response.DashboardResponse;
import com.liquidityhub.dto.response.FXExposureResponse;
import com.liquidityhub.dto.response.IdleCashResponse;
import com.liquidityhub.dto.response.MaturityLadderResponse;
import com.liquidityhub.dto.response.PaymentVolumeResponse;
import com.liquidityhub.dto.response.PoolUtilResponse;
import com.liquidityhub.entity.DailyPosition;
import com.liquidityhub.entity.IntercompanyLoan;
import com.liquidityhub.entity.PaymentInstruction;
import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.PoolMembership;
import com.liquidityhub.entity.PoolStructure;
import com.liquidityhub.entity.enums.AccountType;
import com.liquidityhub.entity.enums.LoanStatus;
import com.liquidityhub.entity.enums.PaymentStatus;
import com.liquidityhub.entity.enums.PlacementStatus;
import com.liquidityhub.entity.enums.PoolStatus;
import com.liquidityhub.entity.enums.MembershipStatus;
import com.liquidityhub.repository.DailyPositionRepository;
import com.liquidityhub.repository.IntercompanyLoanRepository;
import com.liquidityhub.repository.PaymentInstructionRepository;
import com.liquidityhub.repository.PlacementRepository;
import com.liquidityhub.repository.PoolMembershipRepository;
import com.liquidityhub.repository.PoolStructureRepository;
import com.liquidityhub.security.EntityAccessGuard;
import com.liquidityhub.service.AnalyticsService;
import com.liquidityhub.service.PlacementService;
import com.liquidityhub.util.MoneyUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only analytics computed from the underlying treasury data set.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {

    private static final int PERCENT_SCALE = 2;

    private final DailyPositionRepository positionRepository;
    private final PlacementRepository placementRepository;
    private final IntercompanyLoanRepository loanRepository;
    private final PaymentInstructionRepository paymentRepository;
    private final PoolStructureRepository poolRepository;
    private final PoolMembershipRepository membershipRepository;
    private final PlacementService placementService;

    @Override
    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(Long requestedEntityId, LocalDate date) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        final Long entityId = (scopedEntityId != null) ? scopedEntityId : requestedEntityId;
        List<DailyPosition> positions = positionsFor(entityId, date);

        BigDecimal totalClosing = BigDecimal.ZERO;
        Map<String, BigDecimal> closingByCurrency = new HashMap<>();
        for (DailyPosition position : positions) {
            totalClosing = totalClosing.add(position.getClosingBalance());
            closingByCurrency.merge(position.getCurrency(), position.getClosingBalance(), BigDecimal::add);
        }

        List<Placement> activePlacements = placementRepository.findByStatus(PlacementStatus.ACTIVE).stream()
                .filter(p -> entityId == null
                        || (p.getEntity() != null && entityId.equals(p.getEntity().getEntityId())))
                .toList();
        BigDecimal placementPrincipal = BigDecimal.ZERO;
        for (Placement placement : activePlacements) {
            placementPrincipal = placementPrincipal.add(placement.getPrincipal());
        }

        List<IntercompanyLoan> activeLoans = loanRepository
                .findByStatusIn(List.of(LoanStatus.ACTIVE, LoanStatus.PARTIALLY_REPAID)).stream()
                .filter(loan -> entityId == null || matchesLoanEntity(loan, entityId))
                .toList();
        BigDecimal loanOutstanding = BigDecimal.ZERO;
        for (IntercompanyLoan loan : activeLoans) {
            loanOutstanding = loanOutstanding.add(loan.getOutstandingBalance());
        }

        return DashboardResponse.builder()
                .asOfDate(date)
                .entityId(entityId)
                .totalAccounts(positions.size())
                .totalClosingBalance(MoneyUtil.scaled(totalClosing))
                .closingBalanceByCurrency(closingByCurrency)
                .activePlacementCount(activePlacements.size())
                .activePlacementPrincipal(MoneyUtil.scaled(placementPrincipal))
                .activeLoanCount(activeLoans.size())
                .totalLoanOutstanding(MoneyUtil.scaled(loanOutstanding))
                .pendingPaymentCount(paymentRepository.countByStatus(PaymentStatus.PENDING))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public MaturityLadderResponse getPlacementLadder() {
        return placementService.getMaturityLadder();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PoolUtilResponse> getPoolUtilisation() {
        LocalDate today = LocalDate.now();
        List<PoolUtilResponse> result = new ArrayList<>();

        for (PoolStructure pool : poolRepository.findAll()) {
            if (pool.getStatus() != PoolStatus.ACTIVE) {
                continue;
            }
            List<PoolMembership> members = membershipRepository
                    .findByPool_PoolIdAndStatus(pool.getPoolId(), MembershipStatus.ACTIVE);

            BigDecimal totalTarget = BigDecimal.ZERO;
            BigDecimal totalBalance = BigDecimal.ZERO;
            for (PoolMembership member : members) {
                totalTarget = totalTarget.add(member.getTargetBalance());
                totalBalance = totalBalance.add(memberClosingBalance(member.getMemberAccount().getAccountId(), today));
            }

            BigDecimal utilisation = totalTarget.signum() > 0
                    ? totalBalance.multiply(BigDecimal.valueOf(100))
                        .divide(totalTarget, PERCENT_SCALE, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            result.add(PoolUtilResponse.builder()
                    .poolId(pool.getPoolId())
                    .poolName(pool.getPoolName())
                    .headerAccountId(pool.getHeaderAccount() != null
                            ? pool.getHeaderAccount().getAccountId() : null)
                    .activeMemberCount(members.size())
                    .totalTargetBalance(MoneyUtil.scaled(totalTarget))
                    .totalMemberBalance(MoneyUtil.scaled(totalBalance))
                    .utilisationPercent(utilisation)
                    .build());
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public IdleCashResponse getIdleCash(Long entityId, LocalDate date) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        if (scopedEntityId != null) {
            entityId = scopedEntityId;
        }
        List<DailyPosition> positions = positionsFor(entityId, date);

        BigDecimal totalIdle = BigDecimal.ZERO;
        Map<String, BigDecimal> idleByCurrency = new HashMap<>();
        int count = 0;
        for (DailyPosition position : positions) {
            boolean isCurrentAccount = position.getAccount() != null
                    && position.getAccount().getAccountType() == AccountType.CURRENT;
            if (isCurrentAccount && position.getClosingBalance().signum() > 0) {
                totalIdle = totalIdle.add(position.getClosingBalance());
                idleByCurrency.merge(position.getCurrency(), position.getClosingBalance(), BigDecimal::add);
                count++;
            }
        }

        return IdleCashResponse.builder()
                .asOfDate(date)
                .entityId(entityId)
                .idleAccountCount(count)
                .totalIdleCash(MoneyUtil.scaled(totalIdle))
                .idleCashByCurrency(idleByCurrency)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public FXExposureResponse getFxExposure(LocalDate date) {
        List<DailyPosition> positions = positionRepository.findByPositionDate(date);
        Map<String, BigDecimal> exposureByCurrency = new HashMap<>();
        for (DailyPosition position : positions) {
            exposureByCurrency.merge(position.getCurrency(), position.getClosingBalance(), BigDecimal::add);
        }
        return FXExposureResponse.builder()
                .asOfDate(date)
                .currencyCount(exposureByCurrency.size())
                .exposureByCurrency(exposureByCurrency)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentVolumeResponse getPaymentVolume(LocalDate from, LocalDate to) {
        List<PaymentInstruction> payments = paymentRepository.findByPaymentDateBetween(from, to);

        BigDecimal totalAmount = BigDecimal.ZERO;
        Map<String, Long> countByStatus = new HashMap<>();
        Map<String, BigDecimal> amountByCurrency = new HashMap<>();
        for (PaymentInstruction payment : payments) {
            totalAmount = totalAmount.add(payment.getAmount());
            countByStatus.merge(payment.getStatus().name(), 1L, Long::sum);
            amountByCurrency.merge(payment.getCurrency(), payment.getAmount(), BigDecimal::add);
        }

        return PaymentVolumeResponse.builder()
                .periodFrom(from)
                .periodTo(to)
                .totalCount(payments.size())
                .totalAmount(MoneyUtil.scaled(totalAmount))
                .countByStatus(countByStatus)
                .amountByCurrency(amountByCurrency)
                .build();
    }

    private List<DailyPosition> positionsFor(Long entityId, LocalDate date) {
        return entityId != null
                ? positionRepository.findByEntity_EntityIdAndPositionDate(entityId, date)
                : positionRepository.findByPositionDate(date);
    }

    private BigDecimal memberClosingBalance(Long accountId, LocalDate date) {
        return positionRepository.findByAccount_AccountIdAndPositionDate(accountId, date)
                .map(DailyPosition::getClosingBalance)
                .orElse(BigDecimal.ZERO);
    }

    private boolean matchesLoanEntity(IntercompanyLoan loan, Long entityId) {
        boolean lenderMatch = loan.getLenderEntity() != null
                && entityId.equals(loan.getLenderEntity().getEntityId());
        boolean borrowerMatch = loan.getBorrowerEntity() != null
                && entityId.equals(loan.getBorrowerEntity().getEntityId());
        return lenderMatch || borrowerMatch;
    }
}
