package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.PoolStatus;
import com.liquidityhub.entity.enums.PoolType;
import com.liquidityhub.entity.enums.SweepFrequency;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A cash pool structure with a header account into which member balances are
 * swept (or from which they are topped up).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "pool_structures")
public class PoolStructure extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "pool_id")
    private Long poolId;

    @Column(name = "pool_name", nullable = false, unique = true, length = 200)
    private String poolName;

    @Enumerated(EnumType.STRING)
    @Column(name = "pool_type", nullable = false, length = 30)
    private PoolType poolType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "header_account_id", nullable = false)
    private BankAccount headerAccount;

    @Column(name = "currency", nullable = false, length = 5)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "sweep_frequency", nullable = false, length = 20)
    private SweepFrequency sweepFrequency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PoolStatus status;
}
