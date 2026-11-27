package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code PaymentInstruction}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

    private Long instructionId;
    private String instructionReference;
    private Long initiatingEntityId;
    private String initiatingEntityName;
    private Long payingAccountId;
    private String payingAccountNumber;
    private Long payingEntityId;
    private String payingEntityName;
    private String beneficiaryName;
    private String beneficiaryAccountRef;
    private BigDecimal amount;
    private String currency;
    private LocalDate paymentDate;
    private String purpose;
    private String paymentMethod;
    private Long makerUserId;
    private String makerUserName;
    private Long authorisedById;
    private String authorisedByName;
    private Long executedById;
    private String executedByName;
    private String rejectionReason;
    private PaymentStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
