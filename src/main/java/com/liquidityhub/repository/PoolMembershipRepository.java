package com.liquidityhub.repository;

import com.liquidityhub.entity.PoolMembership;
import com.liquidityhub.entity.enums.MembershipStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Data access for {@link PoolMembership} aggregates.
 */
@Repository
public interface PoolMembershipRepository extends JpaRepository<PoolMembership, Long> {

    List<PoolMembership> findByPool_PoolId(Long poolId);

    List<PoolMembership> findByPool_PoolIdAndStatus(Long poolId, MembershipStatus status);

    Optional<PoolMembership> findByMembershipIdAndPool_PoolId(Long membershipId, Long poolId);

    boolean existsByPool_PoolIdAndMemberAccount_AccountId(Long poolId, Long memberAccountId);
}
