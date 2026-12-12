package com.fintrack.controller;

import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.CardAndLoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cards-loans")
@RequiredArgsConstructor
@Tag(name = "Credit Cards & Loans", description = "Credit utilization, minimum-due alerts, EMI amortization, and prepayment simulator")
public class CardAndLoanController {

    private final CardAndLoanService service;

    @GetMapping("/cards")
    @Operation(summary = "List credit cards with utilization % and due alerts")
    public ResponseEntity<List<Phase4Dtos.CreditCardResponse>> listCards() {
        return ResponseEntity.ok(service.listCards(SecurityUtils.currentUserId()));
    }

    @PostMapping("/cards")
    @Operation(summary = "Add a credit card")
    public ResponseEntity<Phase4Dtos.CreditCardResponse> createCard(@Valid @RequestBody Phase4Dtos.CreditCardRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCard(SecurityUtils.currentUserId(), req));
    }

    @PostMapping("/cards/{id}/pay")
    @Operation(summary = "Pay credit card balance")
    public ResponseEntity<Phase4Dtos.CreditCardResponse> payCard(
        @PathVariable UUID id,
        @Valid @RequestBody Phase4Dtos.CardPaymentRequest req
    ) {
        return ResponseEntity.ok(service.payCard(SecurityUtils.currentUserId(), id, req));
    }

    @DeleteMapping("/cards/{id}")
    @Operation(summary = "Delete a credit card")
    public ResponseEntity<Void> deleteCard(@PathVariable UUID id) {
        service.deleteCard(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/loans")
    @Operation(summary = "List loans/EMIs with amortization schedule preview")
    public ResponseEntity<List<Phase4Dtos.LoanResponse>> listLoans() {
        return ResponseEntity.ok(service.listLoans(SecurityUtils.currentUserId()));
    }

    @PostMapping("/loans")
    @Operation(summary = "Add a loan or EMI")
    public ResponseEntity<Phase4Dtos.LoanResponse> createLoan(@Valid @RequestBody Phase4Dtos.LoanRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createLoan(SecurityUtils.currentUserId(), req));
    }

    @PostMapping("/loans/{id}/simulate-prepayment")
    @Operation(summary = "Simulate extra monthly or lump-sum prepayment savings")
    public ResponseEntity<Phase4Dtos.PrepaymentSimulationResponse> simulatePrepayment(
        @PathVariable UUID id,
        @RequestParam(defaultValue = "0") BigDecimal extraMonthly,
        @RequestParam(defaultValue = "0") BigDecimal lumpSum
    ) {
        return ResponseEntity.ok(service.simulatePrepayment(SecurityUtils.currentUserId(), id, extraMonthly, lumpSum));
    }

    @DeleteMapping("/loans/{id}")
    @Operation(summary = "Delete a loan")
    public ResponseEntity<Void> deleteLoan(@PathVariable UUID id) {
        service.deleteLoan(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
