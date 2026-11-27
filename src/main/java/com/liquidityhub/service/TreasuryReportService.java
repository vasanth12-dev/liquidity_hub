package com.liquidityhub.service;

import com.liquidityhub.dto.request.GenerateTreasuryReportRequest;
import com.liquidityhub.dto.response.TreasuryReportResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Treasury report generation and retrieval.
 */
public interface TreasuryReportService {

    TreasuryReportResponse generateReport(GenerateTreasuryReportRequest request);

    Page<TreasuryReportResponse> getAllReports(Pageable pageable);

    TreasuryReportResponse getReportById(Long reportId);
}
