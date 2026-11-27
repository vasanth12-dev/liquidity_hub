package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.ReportType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code TreasuryReport}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TreasuryReportResponse {

    private Long reportId;
    private String reportReference;
    private ReportType reportType;
    private String scopeType;
    private String entityScope;
    private LocalDate periodFrom;
    private LocalDate periodTo;
    private String metrics;
    private Long generatedById;
    private String generatedByName;
    private LocalDateTime generatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
