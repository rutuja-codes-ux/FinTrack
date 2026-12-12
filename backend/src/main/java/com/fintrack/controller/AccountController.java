package com.fintrack.controller;

import com.fintrack.dto.account.AccountRequest;
import com.fintrack.dto.account.AccountResponse;
import com.fintrack.dto.account.AccountsSummaryResponse;
import com.fintrack.dto.account.TransferRequest;
import com.fintrack.dto.transaction.TransactionResponse;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
@Tag(name = "Accounts", description = "Cash, bank, card, and UPI wallets with inter-account transfers")
public class AccountController {

    private final AccountService accountService;

    @GetMapping
    @Operation(summary = "List active accounts and total net balance")
    public ResponseEntity<AccountsSummaryResponse> list() {
        return ResponseEntity.ok(accountService.list(SecurityUtils.currentUserId()));
    }

    @PostMapping
    @Operation(summary = "Create a new account or wallet")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody AccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(accountService.create(SecurityUtils.currentUserId(), request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an account")
    public ResponseEntity<AccountResponse> update(
        @PathVariable UUID id,
        @Valid @RequestBody AccountRequest request
    ) {
        return ResponseEntity.ok(accountService.update(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Archive an account")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        accountService.archiveOrDelete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/transfer")
    @Operation(summary = "Transfer funds between two user accounts")
    public ResponseEntity<TransactionResponse> transfer(@Valid @RequestBody TransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(accountService.transfer(SecurityUtils.currentUserId(), request));
    }
}
