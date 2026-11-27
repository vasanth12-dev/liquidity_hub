package com.liquidityhub.controller;

import com.liquidityhub.dto.request.CreateAccountRequest;
import com.liquidityhub.dto.request.CreateSignatoryRequest;
import com.liquidityhub.dto.request.UpdateAccountRequest;
import com.liquidityhub.dto.response.AccountResponse;
import com.liquidityhub.dto.response.ApiResponse;
import com.liquidityhub.dto.response.SignatoryResponse;
import com.liquidityhub.service.AccountService;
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

import java.util.List;

/**
 * Bank account and signatory administration endpoints. Read operations are open
 * to all authenticated roles; mutations are restricted to TREASURY_ADMIN.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
@Tag(name = "Bank Accounts", description = "Bank account and signatory management")
public class AccountController {

    private final AccountService accountService;

    @GetMapping
    @Operation(summary = "List all bank accounts (paged)")
    public ResponseEntity<ApiResponse<Page<AccountResponse>>> getAllAccounts(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(accountService.getAllAccounts(pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a bank account by id")
    public ResponseEntity<ApiResponse<AccountResponse>> getAccountById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(accountService.getAccountById(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Open a new bank account")
    public ResponseEntity<ApiResponse<AccountResponse>> createAccount(
            @Valid @RequestBody CreateAccountRequest request) {
        AccountResponse response = accountService.createAccount(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Account created successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Update a bank account")
    public ResponseEntity<ApiResponse<AccountResponse>> updateAccount(
            @PathVariable Long id, @Valid @RequestBody UpdateAccountRequest request) {
        AccountResponse response = accountService.updateAccount(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Account updated successfully"));
    }

    @PutMapping("/{id}/freeze")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Freeze a bank account")
    public ResponseEntity<ApiResponse<Void>> freezeAccount(@PathVariable Long id) {
        accountService.freezeAccount(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Account frozen successfully"));
    }

    @PutMapping("/{id}/close")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Close a bank account")
    public ResponseEntity<ApiResponse<Void>> closeAccount(@PathVariable Long id) {
        accountService.closeAccount(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Account closed successfully"));
    }

    @GetMapping("/{id}/signatories")
    @Operation(summary = "List signatories of a bank account")
    public ResponseEntity<ApiResponse<List<SignatoryResponse>>> getSignatories(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(accountService.getSignatories(id)));
    }

    @PostMapping("/{id}/signatories")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Add a signatory to a bank account")
    public ResponseEntity<ApiResponse<SignatoryResponse>> addSignatory(
            @PathVariable Long id, @Valid @RequestBody CreateSignatoryRequest request) {
        SignatoryResponse response = accountService.addSignatory(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Signatory added successfully"));
    }

    @PutMapping("/signatories/{id}/revoke")
    @PreAuthorize("hasRole('TREASURY_ADMIN')")
    @Operation(summary = "Revoke a signatory mandate")
    public ResponseEntity<ApiResponse<Void>> revokeSignatory(@PathVariable Long id) {
        accountService.revokeSignatory(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Signatory revoked successfully"));
    }
}
