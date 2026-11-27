package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.TreasuryReportResponse;
import com.liquidityhub.entity.TreasuryReport;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link TreasuryReport} and its response DTO.
 */
@Component
public class TreasuryReportMapper {

    public TreasuryReportResponse toResponse(TreasuryReport report) {
        if (report == null) {
            return null;
        }
        User generatedBy = report.getGeneratedBy();
        return TreasuryReportResponse.builder()
                .reportId(report.getReportId())
                .reportReference(report.getReportReference())
                .reportType(report.getReportType())
                .scopeType(report.getScopeType())
                .entityScope(report.getEntityScope())
                .periodFrom(report.getPeriodFrom())
                .periodTo(report.getPeriodTo())
                .metrics(report.getMetrics())
                .generatedById(generatedBy != null ? generatedBy.getUserId() : null)
                .generatedByName(generatedBy != null ? generatedBy.getName() : null)
                .generatedAt(report.getGeneratedAt())
                .createdAt(report.getCreatedAt())
                .updatedAt(report.getUpdatedAt())
                .build();
    }
}
