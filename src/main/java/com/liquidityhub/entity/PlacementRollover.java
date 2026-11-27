package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.RolloverStatus;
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
 * A rollover instruction for an existing placement. On execution the original
 * placement is marked ROLLED and a successor placement is created.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "placement_rollovers")
public class PlacementRollover extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "rollover_id")
    private Long rolloverId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "placement_id", nullable = false)
    private Placement placement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_placement_id")
    private Placement newPlacement;

    @Column(name = "rollover_date", nullable = false)
    private LocalDate rolloverDate;

    @Column(name = "new_principal", nullable = false, precision = 19, scale = 4)
    private BigDecimal newPrincipal;

    @Column(name = "new_interest_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal newInterestRate;

    @Column(name = "new_maturity_date", nullable = false)
    private LocalDate newMaturityDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "authorised_by_id")
    private User authorisedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RolloverStatus status;
}
