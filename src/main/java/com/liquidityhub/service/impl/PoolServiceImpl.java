package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.AddMemberRequest;
import com.liquidityhub.dto.request.CreatePoolRequest;
import com.liquidityhub.dto.request.UpdateMemberRequest;
import com.liquidityhub.dto.request.UpdatePoolRequest;
import com.liquidityhub.dto.response.MembershipResponse;
import com.liquidityhub.dto.response.PoolDetailResponse;
import com.liquidityhub.dto.response.PoolResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.PoolMembership;
import com.liquidityhub.entity.PoolStructure;
import com.liquidityhub.entity.enums.AccountStatus;
import com.liquidityhub.entity.enums.AccountType;
import com.liquidityhub.entity.enums.MembershipStatus;
import com.liquidityhub.entity.enums.PoolStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.DuplicateResourceException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.PoolMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.PoolMembershipRepository;
import com.liquidityhub.repository.PoolStructureRepository;
import com.liquidityhub.service.PoolService;
import com.liquidityhub.util.MoneyUtil;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Pool structure and membership administration. Enforces account-type and
 * currency consistency between the pool, its header and its members.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PoolServiceImpl implements PoolService {

    private static final String POOL_TYPE = "POOL";
    private static final String MEMBER_TYPE = "MEMBERSHIP";

    private final PoolStructureRepository poolRepository;
    private final PoolMembershipRepository membershipRepository;
    private final BankAccountRepository accountRepository;
    private final PoolMapper poolMapper;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public Page<PoolResponse> getAllPools(Pageable pageable) {
        return poolRepository.findAll(pageable).map(poolMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PoolDetailResponse getPoolById(Long poolId) {
        PoolStructure pool = findPoolOrThrow(poolId);
        List<PoolMembership> members = membershipRepository.findByPool_PoolId(poolId);
        return poolMapper.toDetailResponse(pool, members);
    }

    @Override
    @Transactional
    public PoolResponse createPool(CreatePoolRequest request) {
        if (poolRepository.existsByPoolNameIgnoreCase(request.getPoolName())) {
            throw new DuplicateResourceException("PoolStructure", "name", request.getPoolName());
        }

        BankAccount header = accountRepository.findById(request.getHeaderAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "BankAccount", "id", request.getHeaderAccountId()));

        if (header.getAccountType() != AccountType.POOL_HEADER) {
            throw new BusinessRuleViolationException(
                    "Header account must be of type POOL_HEADER");
        }
        if (!header.getCurrency().equalsIgnoreCase(request.getCurrency())) {
            throw new BusinessRuleViolationException(
                    "Pool currency must match the header account currency");
        }

        PoolStructure pool = PoolStructure.builder()
                .poolName(request.getPoolName())
                .poolType(request.getPoolType())
                .headerAccount(header)
                .currency(request.getCurrency())
                .sweepFrequency(request.getSweepFrequency())
                .status(PoolStatus.ACTIVE)
                .build();

        PoolStructure saved = poolRepository.save(pool);
        log.info("Pool created: {} (id={})", saved.getPoolName(), saved.getPoolId());
        recordAudit(AuditAction.POOL_CREATED, POOL_TYPE, saved.getPoolId());
        return poolMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PoolResponse updatePool(Long poolId, UpdatePoolRequest request) {
        PoolStructure pool = findPoolOrThrow(poolId);
        pool.setPoolName(request.getPoolName());
        pool.setPoolType(request.getPoolType());
        pool.setSweepFrequency(request.getSweepFrequency());

        PoolStructure saved = poolRepository.save(pool);
        log.info("Pool {} updated by {}", poolId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.POOL_UPDATED, POOL_TYPE, saved.getPoolId());
        return poolMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void suspendPool(Long poolId) {
        PoolStructure pool = findPoolOrThrow(poolId);
        if (pool.getStatus() == PoolStatus.SUSPENDED) {
            throw new BusinessRuleViolationException("Pool is already suspended");
        }
        pool.setStatus(PoolStatus.SUSPENDED);
        poolRepository.save(pool);
        log.info("Pool {} suspended by {}", poolId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.POOL_UPDATED, POOL_TYPE, poolId);
    }

    @Override
    @Transactional
    public MembershipResponse addMember(Long poolId, AddMemberRequest request) {
        PoolStructure pool = findPoolOrThrow(poolId);

        BankAccount memberAccount = accountRepository.findById(request.getMemberAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "BankAccount", "id", request.getMemberAccountId()));

        if (memberAccount.getAccountType() != AccountType.POOL_MEMBER) {
            throw new BusinessRuleViolationException(
                    "Member account must be of type POOL_MEMBER");
        }
        if (memberAccount.getStatus() == AccountStatus.CLOSED) {
            throw new BusinessRuleViolationException("Cannot add a closed account to a pool");
        }
        if (!memberAccount.getCurrency().equalsIgnoreCase(pool.getCurrency())) {
            throw new BusinessRuleViolationException(
                    "Member account currency must match the pool currency");
        }
        if (membershipRepository.existsByPool_PoolIdAndMemberAccount_AccountId(
                poolId, memberAccount.getAccountId())) {
            throw new DuplicateResourceException(
                    "PoolMembership", "account", memberAccount.getAccountId());
        }
        if (request.getMinimumBalance().compareTo(request.getTargetBalance()) > 0) {
            throw new BusinessRuleViolationException(
                    "Minimum balance cannot exceed target balance");
        }

        PoolMembership membership = PoolMembership.builder()
                .pool(pool)
                .memberAccount(memberAccount)
                .targetBalance(MoneyUtil.scaled(request.getTargetBalance()))
                .minimumBalance(MoneyUtil.scaled(request.getMinimumBalance()))
                .sweepDirection(request.getSweepDirection())
                .status(MembershipStatus.ACTIVE)
                .build();

        PoolMembership saved = membershipRepository.save(membership);
        log.info("Account {} added to pool {} (membership id={})",
                memberAccount.getAccountId(), poolId, saved.getMembershipId());
        recordAudit(AuditAction.MEMBER_ADDED, MEMBER_TYPE, saved.getMembershipId());
        return poolMapper.toMembershipResponse(saved);
    }

    @Override
    @Transactional
    public MembershipResponse updateMember(Long poolId, Long membershipId, UpdateMemberRequest request) {
        PoolMembership membership = findMembershipOrThrow(membershipId, poolId);
        if (request.getMinimumBalance().compareTo(request.getTargetBalance()) > 0) {
            throw new BusinessRuleViolationException(
                    "Minimum balance cannot exceed target balance");
        }

        membership.setTargetBalance(MoneyUtil.scaled(request.getTargetBalance()));
        membership.setMinimumBalance(MoneyUtil.scaled(request.getMinimumBalance()));
        membership.setSweepDirection(request.getSweepDirection());
        membership.setStatus(request.getStatus());

        PoolMembership saved = membershipRepository.save(membership);
        log.info("Membership {} of pool {} updated by {}",
                membershipId, poolId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.MEMBER_ADDED, MEMBER_TYPE, saved.getMembershipId());
        return poolMapper.toMembershipResponse(saved);
    }

    @Override
    @Transactional
    public void removeMember(Long poolId, Long membershipId) {
        PoolMembership membership = findMembershipOrThrow(membershipId, poolId);
        membership.setStatus(MembershipStatus.INACTIVE);
        membershipRepository.save(membership);
        log.info("Membership {} of pool {} removed (deactivated) by {}",
                membershipId, poolId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.MEMBER_REMOVED, MEMBER_TYPE, membershipId);
    }

    private PoolStructure findPoolOrThrow(Long poolId) {
        return poolRepository.findById(poolId)
                .orElseThrow(() -> new ResourceNotFoundException("PoolStructure", "id", poolId));
    }

    private PoolMembership findMembershipOrThrow(Long membershipId, Long poolId) {
        return membershipRepository.findByMembershipIdAndPool_PoolId(membershipId, poolId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "PoolMembership", "id", membershipId));
    }

    private void recordAudit(String action, String entityType, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, entityType, recordId, SecurityUtil.getClientIp());
    }
}
