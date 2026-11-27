package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.PaymentResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.PaymentInstruction;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link PaymentInstruction} and its response DTO.
 */
@Component
public class PaymentMapper {

    public PaymentResponse toResponse(PaymentInstruction payment) {
        if (payment == null) {
            return null;
        }
        CorporateEntity initiating = payment.getInitiatingEntity();
        CorporateEntity paying = payment.getPayingEntity();
        BankAccount account = payment.getPayingAccount();
        User maker = payment.getMakerUser();
        User authorisedBy = payment.getAuthorisedBy();
        User executedBy = payment.getExecutedBy();
        return PaymentResponse.builder()
                .instructionId(payment.getInstructionId())
                .instructionReference(payment.getInstructionReference())
                .initiatingEntityId(initiating != null ? initiating.getEntityId() : null)
                .initiatingEntityName(initiating != null ? initiating.getEntityName() : null)
                .payingAccountId(account != null ? account.getAccountId() : null)
                .payingAccountNumber(account != null ? account.getAccountNumber() : null)
                .payingEntityId(paying != null ? paying.getEntityId() : null)
                .payingEntityName(paying != null ? paying.getEntityName() : null)
                .beneficiaryName(payment.getBeneficiaryName())
                .beneficiaryAccountRef(payment.getBeneficiaryAccountRef())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .paymentDate(payment.getPaymentDate())
                .purpose(payment.getPurpose())
                .paymentMethod(payment.getPaymentMethod())
                .makerUserId(maker != null ? maker.getUserId() : null)
                .makerUserName(maker != null ? maker.getName() : null)
                .authorisedById(authorisedBy != null ? authorisedBy.getUserId() : null)
                .authorisedByName(authorisedBy != null ? authorisedBy.getName() : null)
                .executedById(executedBy != null ? executedBy.getUserId() : null)
                .executedByName(executedBy != null ? executedBy.getName() : null)
                .rejectionReason(payment.getRejectionReason())
                .status(payment.getStatus())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }
}
