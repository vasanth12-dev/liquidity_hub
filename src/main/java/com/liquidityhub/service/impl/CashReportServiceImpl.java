package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.GenerateCashReportRequest;
import com.liquidityhub.dto.response.CashReportResponse;
import com.liquidityhub.entity.ConsolidatedCashReport;
import com.liquidityhub.entity.DailyPosition;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.ReportStatus;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.mapper.CashReportMapper;
import com.liquidityhub.repository.ConsolidatedCashReportRepository;
import com.liquidityhub.repository.DailyPositionRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.CashReportService;
import com.liquidityhub.util.JsonUtil;
import com.liquidityhub.util.MoneyUtil;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generates and finalises consolidated cash reports. Totals are derived from
 * the confirmed and provisional daily positions for the report date within the
 * requested scope; the net position and FX exposure are computed server-side.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CashReportServiceImpl implements CashReportService {

    private static final String REPORT_TYPE = "REPORT";
    private static final Set<String> VALID_SCOPE_TYPES = Set.of("ALL", "ENTITY", "REGION", "CURRENCY");

    private final ConsolidatedCashReportRepository reportRepository;
    private final DailyPositionRepository positionRepository;
    private final UserRepository userRepository;
    private final CashReportMapper reportMapper;
    private final AuditService auditService;

    @Override
    @Transactional
    public CashReportResponse generateReport(GenerateCashReportRequest request) {
        String scopeType = request.getScopeType().toUpperCase();
        if (!VALID_SCOPE_TYPES.contains(scopeType)) {
            throw new BusinessRuleViolationException(
                    "Scope type must be one of " + VALID_SCOPE_TYPES);
        }

        Long currentUserId = SecurityUtil.getCurrentUserId();
        User generatedBy = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", currentUserId));

        List<DailyPosition> positions = resolvePositions(scopeType, request);

        BigDecimal totalCash = BigDecimal.ZERO;
        BigDecimal totalBorrowings = BigDecimal.ZERO;
        Map<String, BigDecimal> fxExposure = new HashMap<>();

        for (DailyPosition position : positions) {
            BigDecimal closing = position.getClosingBalance();
            if (closing.signum() >= 0) {
                totalCash = totalCash.add(closing);
            } else {
                totalBorrowings = totalBorrowings.add(closing.abs());
            }
            fxExposure.merge(position.getCurrency(), closing, BigDecimal::add);
        }

        BigDecimal scaledCash = MoneyUtil.scaled(totalCash);
        BigDecimal scaledBorrowings = MoneyUtil.scaled(totalBorrowings);

        ConsolidatedCashReport report = ConsolidatedCashReport.builder()
                .reportDate(request.getReportDate())
                .entityScope(request.getEntityScope())
                .scopeType(scopeType)
                .totalCashInHand(scaledCash)
                .totalBorrowings(scaledBorrowings)
                .netCashPosition(MoneyUtil.scaled(scaledCash.subtract(scaledBorrowings)))
                .fxExposureSummary(JsonUtil.toJson(fxExposure))
                .generatedBy(generatedBy)
                .status(ReportStatus.DRAFT)
                .build();

        ConsolidatedCashReport saved = reportRepository.save(report);
        log.info("Cash report generated for {} scope={} on {} (id={})",
                request.getEntityScope(), scopeType, request.getReportDate(), saved.getReportId());
        recordAudit(AuditAction.REPORT_GENERATED, saved.getReportId());
        return reportMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public CashReportResponse finaliseReport(Long reportId) {
        ConsolidatedCashReport report = findReportOrThrow(reportId);
        if (report.getStatus() == ReportStatus.FINALISED) {
            throw new BusinessRuleViolationException("Report is already finalised");
        }
        report.setStatus(ReportStatus.FINALISED);
        ConsolidatedCashReport saved = reportRepository.save(report);
        log.info("Cash report {} finalised by {}", reportId, SecurityUtil.getCurrentUserEmail());
        recordAudit(AuditAction.REPORT_FINALISED, saved.getReportId());
        return reportMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CashReportResponse> getAllReports(Pageable pageable) {
        return reportRepository.findAll(pageable).map(reportMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public CashReportResponse getReportById(Long reportId) {
        return reportMapper.toResponse(findReportOrThrow(reportId));
    }

    private List<DailyPosition> resolvePositions(String scopeType, GenerateCashReportRequest request) {
        List<DailyPosition> all = positionRepository.findByPositionDate(request.getReportDate());
        return switch (scopeType) {
            case "ENTITY" -> all.stream()
                    .filter(p -> p.getEntity() != null
                            && request.getEntityScope().equalsIgnoreCase(p.getEntity().getEntityName()))
                    .toList();
            case "REGION" -> all.stream()
                    .filter(p -> p.getEntity() != null
                            && request.getEntityScope().equalsIgnoreCase(p.getEntity().getTreasuryRegionId()))
                    .toList();
            case "CURRENCY" -> all.stream()
                    .filter(p -> request.getEntityScope().equalsIgnoreCase(p.getCurrency()))
                    .toList();
            default -> all;
        };
    }

    private ConsolidatedCashReport findReportOrThrow(Long reportId) {
        return reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("ConsolidatedCashReport", "id", reportId));
    }

    private void recordAudit(String action, Long recordId) {
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                action, REPORT_TYPE, recordId, SecurityUtil.getClientIp());
    }
}
