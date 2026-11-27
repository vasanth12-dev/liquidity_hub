package com.liquidityhub.controller;

import com.liquidityhub.dto.request.CreatePaymentRequest;
import com.liquidityhub.dto.request.RejectPaymentRequest;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.PaymentResponse;
import com.liquidityhub.service.PaymentService;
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
 * Payment instruction endpoints implementing the maker-checker-executor
 * workflow.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Payment instruction workflow")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @PreAuthorize("hasAnyRole('CASH_OPS', 'TREASURY_ANALYST', 'TREASURY_ADMIN')")
    @Operation(summary = "Create a payment instruction (pending)")
    public ResponseEntity<ApiResponse<PaymentResponse>> createPayment(
            @Valid @RequestBody CreatePaymentRequest request) {
        PaymentResponse response = paymentService.createPayment(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Payment created successfully"));
    }

    @GetMapping
    @Operation(summary = "List all payment instructions (paged)")
    public ResponseEntity<ApiResponse<Page<PaymentResponse>>> getAllPayments(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getAllPayments(pageable)));
    }

    @GetMapping("/pending-approval")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "List payments pending approval (paged)")
    public ResponseEntity<ApiResponse<Page<PaymentResponse>>> getPendingApproval(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getPendingApproval(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a payment instruction by id")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getPaymentById(id)));
    }

    @PutMapping("/{id}/authorise")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Authorise a pending payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> authorisePayment(@PathVariable Long id) {
        PaymentResponse response = paymentService.authorisePayment(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Payment authorised successfully"));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Reject a pending payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> rejectPayment(
            @PathVariable Long id, @Valid @RequestBody RejectPaymentRequest request) {
        PaymentResponse response = paymentService.rejectPayment(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Payment rejected successfully"));
    }

    @PutMapping("/{id}/execute")
    @PreAuthorize("hasAnyRole('CASH_OPS', 'TREASURY_ADMIN')")
    @Operation(summary = "Execute an authorised payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> executePayment(@PathVariable Long id) {
        PaymentResponse response = paymentService.executePayment(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Payment executed successfully"));
    }

    @PutMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CASH_OPS', 'TREASURY_MANAGER', 'TREASURY_ADMIN')")
    @Operation(summary = "Cancel a payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> cancelPayment(@PathVariable Long id) {
        PaymentResponse response = paymentService.cancelPayment(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Payment cancelled successfully"));
    }
}
