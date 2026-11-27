package com.liquidityhub.service;

import com.liquidityhub.dto.request.CreateAccountRequest;
import com.liquidityhub.dto.request.CreateSignatoryRequest;
import com.liquidityhub.dto.request.UpdateAccountRequest;
import com.liquidityhub.dto.response.AccountResponse;
import com.liquidityhub.dto.response.SignatoryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Bank account and signatory administration operations.
 */
public interface AccountService {

    Page<AccountResponse> getAllAccounts(Pageable pageable);

    AccountResponse getAccountById(Long accountId);

    AccountResponse createAccount(CreateAccountRequest request);

    AccountResponse updateAccount(Long accountId, UpdateAccountRequest request);

    void freezeAccount(Long accountId);

    void closeAccount(Long accountId);

    List<SignatoryResponse> getSignatories(Long accountId);

    SignatoryResponse addSignatory(Long accountId, CreateSignatoryRequest request);

    void revokeSignatory(Long signatoryId);
}
