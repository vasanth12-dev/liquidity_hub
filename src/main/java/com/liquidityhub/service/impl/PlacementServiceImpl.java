package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.CreatePlacementRequest;
import com.liquidityhub.dto.request.CreateRolloverRequest;
import com.liquidityhub.dto.response.MaturityBucketResponse;
import com.liquidityhub.dto.response.MaturityLadderResponse;
import com.liquidityhub.dto.response.PlacementResponse;
import com.liquidityhub.dto.response.RolloverResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.PlacementRollover;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.NotificationCategory;
import com.liquidityhub.entity.enums.NotificationPriority;
import com.liquidityhub.entity.enums.PlacementStatus;
import com.liquidityhub.entity.enums.RolloverStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.InvalidStatusTransitionException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.PlacementMapper;
import com.liquidityhub.mapper.RolloverMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.PlacementRepository;
import com.liquidityhub.repository.PlacementRolloverRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.security.EntityAccessGuard;
import com.liquidityhub.service.NotificationPublisher;
import com.liquidityhub.service.PlacementService;
import com.liquidityhub.util.InterestCalculationUtil;
import com.liquidityhub.util.MoneyUtil;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Placement and rollover management with the maker-checker control and
 * server-side interest computation.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlacementServiceImpl implements PlacementService {

    private static final String PLACEMENT_TYPE = "PLACEMENT";
    private static final String ROLLOVER_TYPE = "ROLLOVER";

    private static final List<BucketDef> BUCKET_DEFS = List.of(
            new BucketDef("0-7 days", 0, 7),
            new BucketDef("8-30 days", 8, 30),
            new BucketDef("31-90 days", 31, 90),
            new BucketDef("91-180 days", 91, 180),
            new BucketDef("181-365 days", 181, 365),
            new BucketDef("365+ days", 366, Integer.MAX_VALUE));

    private final PlacementRepository placementRepository;
    private final PlacementRolloverRepository rolloverRepository;
    private final CorporateEntityRepository entityRepository;
    private final BankAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final PlacementMapper placementMapper;
    private final RolloverMapper rolloverMapper;
    private final AuditService auditService;
    private final NotificationPublisher notificationPublisher;

    @Override
    @Transactional
    public PlacementResponse createPlacement(CreatePlacementRequest request) {
        if (!request.getMaturityDate().isAfter(request.getPlacementDate())) {
            throw new BusinessRuleViolationException("Maturity date must be after the placement date");
        }
        EntityAccessGuard.assertCanAccessEntity(request.getEntityId());

        CorporateEntity entity = entityRepository.findById(request.getEntityId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CorporateEntity", "id", request.getEntityId()));
        BankAccount account = accountRepository.findById(request.getBankAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "BankAccount", "id", request.getBankAccountId()));
        User maker = currentUser();

        BigDecimal expectedInterest = InterestCalculationUtil.computeInterest(
                request.getPrincipal(), request.getInterestRate(),
                request.getPlacementDate(), request.getMaturityDate(), request.getInterestBasis());

        Placement placement = Placement.builder()
                .entity(entity)
                .bankAccount(account)
                .placementType(request.getPlacementType())
                .principal(MoneyUtil.scaled(request.getPrincipal()))
                .currency(request.getCurrency())
                .interestRate(request.getInterestRate())
                .interestBasis(request.getInterestBasis())
                .placementDate(request.getPlacementDate())
                .maturityDate(request.getMaturityDate())
                .expectedInterest(expectedInterest)
                .makerUser(maker)
                .status(PlacementStatus.PENDING_APPROVAL)
                .build();

        Placement saved = placementRepository.save(placement);
        log.info("Placement created (id={}) by maker {}", saved.getPlacementId(), maker.getEmail());
        recordAudit(AuditAction.PLACEMENT_CREATED, PLACEMENT_TYPE, saved.getPlacementId());
        notificationPublisher.notifyUser(maker.getUserId(),
                "Placement created",
                "Placement #" + saved.getPlacementId() + " for " + saved.getPrincipal() + " "
                        + saved.getCurrency() + " is pending approval.",
                NotificationCategory.PLACEMENT, NotificationPriority.MEDIUM);
        return placementMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PlacementResponse approvePlacement(Long placementId) {
        Placement placement = findPlacementOrThrow(placementId);
        if (placement.getStatus() != PlacementStatus.PENDING_APPROVAL) {
            throw new InvalidStatusTransitionException(
                    "Placement", placement.getStatus().name(), PlacementStatus.ACTIVE.name());
        }

        User checker = currentUser();
        MakerCheckerValidator.validate(placement.getMakerUser().getUserId(), checker.getUserId());

        placement.setCheckerUser(checker);
        placement.setStatus(PlacementStatus.ACTIVE);
        Placement saved = placementRepository.save(placement);
        log.info("Placement {} approved by checker {}", placementId, checker.getEmail());
        recordAudit(AuditAction.PLACEMENT_APPROVED, PLACEMENT_TYPE, saved.getPlacementId());
        notificationPublisher.notifyUser(placement.getMakerUser().getUserId(),
                "Placement approved",
                "Placement #" + saved.getPlacementId() + " has been approved and is now ACTIVE.",
                NotificationCategory.PLACEMENT, NotificationPriority.MEDIUM);
        return placementMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PlacementResponse withdrawPlacement(Long placementId) {
        Placement placement = findPlacementOrThrow(placementId);
        if (placement.getStatus() != PlacementStatus.ACTIVE) {
            throw new InvalidStatusTransitionException(
                    "Placement", placement.getStatus().name(),
                    PlacementStatus.PRE_MATURELY_WITHDRAWN.name());
        }
        placement.setStatus(PlacementStatus.PRE_MATURELY_WITHDRAWN);
        Placement saved = placementRepository.save(placement);
        log.info("Placement {} withdrawn by {}", placementId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.PLACEMENT_WITHDRAWN, PLACEMENT_TYPE, saved.getPlacementId());
        return placementMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PlacementResponse> getAllPlacements(Pageable pageable) {
        Long scopedEntityId = EntityAccessGuard.scopedEntityId();
        Page<Placement> placements = (scopedEntityId == null)
                ? placementRepository.findAll(pageable)
                : placementRepository.findByEntity_EntityId(scopedEntityId, pageable);
        return placements.map(placementMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PlacementResponse getPlacementById(Long placementId) {
        Placement placement = findPlacementOrThrow(placementId);
        EntityAccessGuard.assertCanAccessEntity(placement.getEntity().getEntityId());
        return placementMapper.toResponse(placement);
    }

    @Override
    @Transactional(readOnly = true)
    public MaturityLadderResponse getMaturityLadder() {
        LocalDate today = LocalDate.now();
        List<Placement> active = placementRepository.findByStatus(PlacementStatus.ACTIVE);

        BigDecimal[] principalByBucket = newZeroArray(BUCKET_DEFS.size());
        BigDecimal[] interestByBucket = newZeroArray(BUCKET_DEFS.size());
        int[] countByBucket = new int[BUCKET_DEFS.size()];

        BigDecimal totalPrincipal = BigDecimal.ZERO;
        BigDecimal totalInterest = BigDecimal.ZERO;

        for (Placement placement : active) {
            long daysToMaturity = Math.max(0, ChronoUnit.DAYS.between(today, placement.getMaturityDate()));
            int index = bucketIndex(daysToMaturity);
            principalByBucket[index] = principalByBucket[index].add(placement.getPrincipal());
            interestByBucket[index] = interestByBucket[index].add(placement.getExpectedInterest());
            countByBucket[index]++;
            totalPrincipal = totalPrincipal.add(placement.getPrincipal());
            totalInterest = totalInterest.add(placement.getExpectedInterest());
        }

        List<MaturityBucketResponse> buckets = new ArrayList<>();
        for (int i = 0; i < BUCKET_DEFS.size(); i++) {
            BucketDef def = BUCKET_DEFS.get(i);
            buckets.add(MaturityBucketResponse.builder()
                    .label(def.label())
                    .fromDays(def.from())
                    .toDays(def.to())
                    .placementCount(countByBucket[i])
                    .totalPrincipal(MoneyUtil.scaled(principalByBucket[i]))
                    .totalExpectedInterest(MoneyUtil.scaled(interestByBucket[i]))
                    .build());
        }

        return MaturityLadderResponse.builder()
                .asOfDate(today)
                .totalActivePlacements(active.size())
                .totalPrincipal(MoneyUtil.scaled(totalPrincipal))
                .totalExpectedInterest(MoneyUtil.scaled(totalInterest))
                .buckets(buckets)
                .build();
    }

    @Override
    @Transactional
    public RolloverResponse createRollover(Long placementId, CreateRolloverRequest request) {
        Placement placement = findPlacementOrThrow(placementId);
        if (placement.getStatus() != PlacementStatus.ACTIVE) {
            throw new BusinessRuleViolationException("Only an active placement can be rolled over");
        }

        LocalDate rolloverDate = LocalDate.now();
        if (!request.getNewMaturityDate().isAfter(rolloverDate)) {
            throw new BusinessRuleViolationException("New maturity date must be in the future");
        }

        PlacementRollover rollover = PlacementRollover.builder()
                .placement(placement)
                .rolloverDate(rolloverDate)
                .newPrincipal(MoneyUtil.scaled(request.getNewPrincipal()))
                .newInterestRate(request.getNewInterestRate())
                .newMaturityDate(request.getNewMaturityDate())
                .status(RolloverStatus.PENDING)
                .build();

        PlacementRollover saved = rolloverRepository.save(rollover);
        log.info("Rollover created (id={}) for placement {} by {}",
                saved.getRolloverId(), placementId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.ROLLOVER_CREATED, ROLLOVER_TYPE, saved.getRolloverId());
        return rolloverMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public RolloverResponse approveRollover(Long rolloverId) {
        PlacementRollover rollover = rolloverRepository.findById(rolloverId)
                .orElseThrow(() -> new ResourceNotFoundException("PlacementRollover", "id", rolloverId));
        if (rollover.getStatus() != RolloverStatus.PENDING) {
            throw new InvalidStatusTransitionException(
                    "Rollover", rollover.getStatus().name(), RolloverStatus.EXECUTED.name());
        }

        Placement original = rollover.getPlacement();
        if (original.getStatus() != PlacementStatus.ACTIVE) {
            throw new BusinessRuleViolationException(
                    "The placement being rolled is no longer active");
        }

        User authoriser = currentUser();
        MakerCheckerValidator.validate(original.getMakerUser().getUserId(), authoriser.getUserId());

        original.setStatus(PlacementStatus.ROLLED);
        placementRepository.save(original);

        BigDecimal expectedInterest = InterestCalculationUtil.computeInterest(
                rollover.getNewPrincipal(), rollover.getNewInterestRate(),
                rollover.getRolloverDate(), rollover.getNewMaturityDate(), original.getInterestBasis());

        Placement successor = Placement.builder()
                .entity(original.getEntity())
                .bankAccount(original.getBankAccount())
                .placementType(original.getPlacementType())
                .principal(rollover.getNewPrincipal())
                .currency(original.getCurrency())
                .interestRate(rollover.getNewInterestRate())
                .interestBasis(original.getInterestBasis())
                .placementDate(rollover.getRolloverDate())
                .maturityDate(rollover.getNewMaturityDate())
                .expectedInterest(expectedInterest)
                .makerUser(original.getMakerUser())
                .checkerUser(authoriser)
                .status(PlacementStatus.ACTIVE)
                .build();
        Placement savedSuccessor = placementRepository.save(successor);

        rollover.setNewPlacement(savedSuccessor);
        rollover.setAuthorisedBy(authoriser);
        rollover.setStatus(RolloverStatus.EXECUTED);
        PlacementRollover saved = rolloverRepository.save(rollover);

        log.info("Rollover {} executed by {}: placement {} rolled into {}",
                rolloverId, authoriser.getEmail(), original.getPlacementId(), savedSuccessor.getPlacementId());
        recordAudit(AuditAction.ROLLOVER_APPROVED, ROLLOVER_TYPE, saved.getRolloverId());
        return rolloverMapper.toResponse(saved);
    }

    private int bucketIndex(long daysToMaturity) {
        for (int i = 0; i < BUCKET_DEFS.size(); i++) {
            BucketDef def = BUCKET_DEFS.get(i);
            if (daysToMaturity >= def.from() && daysToMaturity <= def.to()) {
                return i;
            }
        }
        return BUCKET_DEFS.size() - 1;
    }

    private BigDecimal[] newZeroArray(int size) {
        BigDecimal[] array = new BigDecimal[size];
        for (int i = 0; i < size; i++) {
            array[i] = BigDecimal.ZERO;
        }
        return array;
    }

    private Placement findPlacementOrThrow(Long placementId) {
        return placementRepository.findById(placementId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement", "id", placementId));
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

    /**
     * Internal definition of a maturity ladder bucket.
     */
    private record BucketDef(String label, int from, int to) {
    }
}
