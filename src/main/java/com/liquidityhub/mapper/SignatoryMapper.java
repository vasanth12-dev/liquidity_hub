package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.SignatoryResponse;
import com.liquidityhub.entity.AccountSignatory;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link AccountSignatory} and its response DTO.
 */
@Component
public class SignatoryMapper {

    public SignatoryResponse toResponse(AccountSignatory signatory) {
        if (signatory == null) {
            return null;
        }
        User user = signatory.getUser();
        return SignatoryResponse.builder()
                .signatoryId(signatory.getSignatoryId())
                .accountId(signatory.getAccount() != null ? signatory.getAccount().getAccountId() : null)
                .userId(user != null ? user.getUserId() : null)
                .userName(user != null ? user.getName() : null)
                .authorisationLevel(signatory.getAuthorisationLevel())
                .effectiveDate(signatory.getEffectiveDate())
                .status(signatory.getStatus())
                .createdAt(signatory.getCreatedAt())
                .updatedAt(signatory.getUpdatedAt())
                .build();
    }
}
