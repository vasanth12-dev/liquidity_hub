package com.liquidityhub.controller;

import com.liquidityhub.dto.request.AccrueInterestRequest;
import com.liquidityhub.dto.request.CreateLoanRequest;
import com.liquidityhub.dto.request.RepayLoanRequest;
import com.liquidityhub.dto.request.SettleInterestRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.InterestResponse;
import com.liquidityhub.dto.response.LoanDetailResponse;
import com.liquidityhub.dto.response.LoanResponse;
import com.liquidityhub.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Intercompany loan and interest endpoints. Loan origination, repayment,
 * accrual and settlement are performed by IC loan officers; approval by
 * treasury managers; reads are open to all roles.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/ic-loans")
@RequiredArgsConstructor
@Tag(name = "Intercompany Loans", description = "Intercompany loan and interest management")
public class LoanController {

    private final LoanService loanService;

    @PostMapping
    @PreAuthorize("hasAnyRole('IC_LOAN_OFFICER', 'TREASURY_ADMIN')")
    @Operation(summary = "Create an intercompany loan (pending approval)")
    public ResponseEntity<ApiResponse<LoanResponse>> createLoan(
            @Valid @RequestBody CreateLoanRequest request) {
        LoanResponse response = loanService.createLoan(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Loan created successfully"));
    }

    @GetMapping
    @Operation(summary = "List all intercompany loans (paged)")
    public ResponseEntity<ApiResponse<Page<LoanResponse>>> getAllLoans(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(loanService.getAllLoans(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a loan with its interest schedule")
    public ResponseEntity<ApiResponse<LoanDetailResponse>> getLoanById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(loanService.getLoanById(id)));
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Approve a pending intercompany loan")
    public ResponseEntity<ApiResponse<LoanResponse>> approveLoan(@PathVariable Long id) {
        LoanResponse response = loanService.approveLoan(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Loan approved successfully"));
    }

    @PutMapping("/{id}/repay")
    @PreAuthorize("hasAnyRole('IC_LOAN_OFFICER', 'TREASURY_ADMIN')")
    @Operation(summary = "Record a repayment against a loan")
    public ResponseEntity<ApiResponse<LoanResponse>> repayLoan(
            @PathVariable Long id, @Valid @RequestBody RepayLoanRequest request) {
        LoanResponse response = loanService.repayLoan(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Repayment recorded successfully"));
    }

    @PostMapping("/{id}/accrue")
    @PreAuthorize("hasAnyRole('IC_LOAN_OFFICER', 'TREASURY_ADMIN')")
    @Operation(summary = "Accrue interest for a loan period (YYYY-MM)")
    public ResponseEntity<ApiResponse<InterestResponse>> accrueInterest(
            @PathVariable Long id, @Valid @RequestBody AccrueInterestRequest request) {
        InterestResponse response = loanService.accrueInterest(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Interest accrued successfully"));
    }

    @GetMapping("/{id}/interest")
    @Operation(summary = "List interest accruals for a loan (paged)")
    public ResponseEntity<ApiResponse<Page<InterestResponse>>> getInterest(
            @PathVariable Long id, @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(loanService.getInterest(id, pageable)));
    }

    @PutMapping("/interest/{id}/settle")
    @PreAuthorize("hasAnyRole('IC_LOAN_OFFICER', 'TREASURY_ADMIN')")
    @Operation(summary = "Settle all or part of an accrued interest amount")
    public ResponseEntity<ApiResponse<InterestResponse>> settleInterest(
            @PathVariable Long id, @Valid @RequestBody SettleInterestRequest request) {
        InterestResponse response = loanService.settleInterest(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Interest settled successfully"));
    }
}
