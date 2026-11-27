package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.MembershipStatus;
import com.liquidityhub.entity.enums.SweepDirection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Membership of a bank account in a pool, including the target and minimum
 * balances that drive automated sweeping and top-up.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "pool_memberships",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_pool_member",
                columnNames = {"pool_id", "member_account_id"}))
public class PoolMembership extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "membership_id")
    private Long membershipId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pool_id", nullable = false)
    private PoolStructure pool;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_account_id", nullable = false)
    private BankAccount memberAccount;

    @Column(name = "target_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal targetBalance;

    @Column(name = "minimum_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal minimumBalance;

    @Enumerated(EnumType.STRING)
    @Column(name = "sweep_direction", nullable = false, length = 20)
    private SweepDirection sweepDirection;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private MembershipStatus status;
}
