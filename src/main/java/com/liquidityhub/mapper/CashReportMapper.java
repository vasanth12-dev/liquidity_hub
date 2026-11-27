package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.CashReportResponse;
import com.liquidityhub.entity.ConsolidatedCashReport;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link ConsolidatedCashReport} and its response DTO.
 */
@Component
public class CashReportMapper {

    public CashReportResponse toResponse(ConsolidatedCashReport report) {
        if (report == null) {
            return null;
        }
        User generatedBy = report.getGeneratedBy();
        return CashReportResponse.builder()
                .reportId(report.getReportId())
                .reportDate(report.getReportDate())
                .entityScope(report.getEntityScope())
                .scopeType(report.getScopeType())
                .totalCashInHand(report.getTotalCashInHand())
                .totalBorrowings(report.getTotalBorrowings())
                .netCashPosition(report.getNetCashPosition())
                .fxExposureSummary(report.getFxExposureSummary())
                .generatedById(generatedBy != null ? generatedBy.getUserId() : null)
                .generatedByName(generatedBy != null ? generatedBy.getName() : null)
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .updatedAt(report.getUpdatedAt())
                .build();
    }
}
