package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.ReportStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code ConsolidatedCashReport}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CashReportResponse {

    private Long reportId;
    private LocalDate reportDate;
    private String entityScope;
    private String scopeType;
    private BigDecimal totalCashInHand;
    private BigDecimal totalBorrowings;
    private BigDecimal netCashPosition;
    private String fxExposureSummary;
    private Long generatedById;
    private String generatedByName;
    private ReportStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
