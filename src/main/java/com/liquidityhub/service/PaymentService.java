package com.liquidityhub.service;

import com.liquidityhub.dto.request.CreatePaymentRequest;
import com.liquidityhub.dto.request.RejectPaymentRequest;
import com.liquidityhub.dto.response.PaymentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Payment instruction operations and state-machine transitions.
 */
public interface PaymentService {

    PaymentResponse createPayment(CreatePaymentRequest request);

    PaymentResponse authorisePayment(Long instructionId);

    PaymentResponse rejectPayment(Long instructionId, RejectPaymentRequest request);

    PaymentResponse executePayment(Long instructionId);

    PaymentResponse cancelPayment(Long instructionId);

    Page<PaymentResponse> getAllPayments(Pageable pageable);

    PaymentResponse getPaymentById(Long instructionId);

    Page<PaymentResponse> getPendingApproval(Pageable pageable);
}
