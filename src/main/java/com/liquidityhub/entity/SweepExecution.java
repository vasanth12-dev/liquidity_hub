package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.SweepStatus;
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

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Record of a single sweep run for a pool, capturing the aggregate amount
 * moved, members affected and the resulting header balance.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "sweep_executions")
public class SweepExecution extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "sweep_id")
    private Long sweepId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pool_id", nullable = false)
    private PoolStructure pool;

    @Column(name = "execution_date", nullable = false)
    private LocalDate executionDate;

    @Column(name = "total_sweep_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalSweepAmount;

    @Column(name = "members_swept", nullable = false)
    private int membersSwept;

    @Column(name = "header_balance_after", nullable = false, precision = 19, scale = 4)
    private BigDecimal headerBalanceAfter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triggered_by_user_id")
    private User triggeredByUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SweepStatus status;
}
