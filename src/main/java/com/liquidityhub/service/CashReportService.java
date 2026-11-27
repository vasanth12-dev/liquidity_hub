package com.liquidityhub.service;

import com.liquidityhub.dto.request.GenerateCashReportRequest;
import com.liquidityhub.dto.response.CashReportResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Consolidated cash report operations.
 */
public interface CashReportService {

    CashReportResponse generateReport(GenerateCashReportRequest request);

    CashReportResponse finaliseReport(Long reportId);

    Page<CashReportResponse> getAllReports(Pageable pageable);

    CashReportResponse getReportById(Long reportId);
}
