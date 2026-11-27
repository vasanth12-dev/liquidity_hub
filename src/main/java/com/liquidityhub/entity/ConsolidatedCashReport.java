package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.ReportStatus;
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
 * A point-in-time consolidated cash report over a defined scope. The
 * {@code netCashPosition} is computed server-side as
 * {@code totalCashInHand - totalBorrowings}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "consolidated_cash_reports")
public class ConsolidatedCashReport extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    private Long reportId;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @Column(name = "entity_scope", nullable = false, length = 200)
    private String entityScope;

    @Column(name = "scope_type", nullable = false, length = 20)
    private String scopeType;

    @Column(name = "total_cash_in_hand", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalCashInHand;

    @Column(name = "total_borrowings", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalBorrowings;

    @Column(name = "net_cash_position", nullable = false, precision = 19, scale = 4)
    private BigDecimal netCashPosition;

    @Column(name = "fx_exposure_summary", columnDefinition = "TEXT")
    private String fxExposureSummary;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "generated_by_id", nullable = false)
    private User generatedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReportStatus status;
}
