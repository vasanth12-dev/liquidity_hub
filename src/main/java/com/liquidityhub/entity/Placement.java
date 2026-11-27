package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.InterestBasis;
import com.liquidityhub.entity.enums.PlacementStatus;
import com.liquidityhub.entity.enums.PlacementType;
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
 * A treasury placement (deposit / money-market / T-bill) subject to the
 * maker-checker control. The {@code expectedInterest} is computed server-side.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "placements")
public class Placement extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "placement_id")
    private Long placementId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entity_id", nullable = false)
    private CorporateEntity entity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bank_account_id", nullable = false)
    private BankAccount bankAccount;

    @Enumerated(EnumType.STRING)
    @Column(name = "placement_type", nullable = false, length = 30)
    private PlacementType placementType;

    @Column(name = "principal", nullable = false, precision = 19, scale = 4)
    private BigDecimal principal;

    @Column(name = "currency", nullable = false, length = 5)
    private String currency;

    @Column(name = "interest_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal interestRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "interest_basis", nullable = false, length = 20)
    private InterestBasis interestBasis;

    @Column(name = "placement_date", nullable = false)
    private LocalDate placementDate;

    @Column(name = "maturity_date", nullable = false)
    private LocalDate maturityDate;

    @Column(name = "expected_interest", nullable = false, precision = 19, scale = 4)
    private BigDecimal expectedInterest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "maker_user_id", nullable = false)
    private User makerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checker_user_id")
    private User checkerUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PlacementStatus status;
}
