package com.fintrack.controller;

import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.SplitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/splits")
@RequiredArgsConstructor
@Tag(name = "Split Expenses", description = "Shared expense groups and who-owes-whom ledger")
public class SplitController {

    private final SplitService splitService;

    @GetMapping("/groups")
    @Operation(summary = "List split groups and net member balances")
    public ResponseEntity<List<SplitDtos.GroupResponse>> listGroups() {
        return ResponseEntity.ok(splitService.listGroups(SecurityUtils.currentUserId()));
    }

    @PostMapping("/groups")
    @Operation(summary = "Create a split group")
    public ResponseEntity<SplitDtos.GroupResponse> createGroup(
        @Valid @RequestBody SplitDtos.CreateGroupRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(splitService.createGroup(SecurityUtils.currentUserId(), request));
    }

    @DeleteMapping("/groups/{groupId}")
    @Operation(summary = "Delete a split group")
    public ResponseEntity<Void> deleteGroup(@PathVariable UUID groupId) {
        splitService.deleteGroup(SecurityUtils.currentUserId(), groupId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/groups/{groupId}/expenses")
    @Operation(summary = "List shared expenses in a group")
    public ResponseEntity<List<SplitDtos.ExpenseResponse>> listExpenses(@PathVariable UUID groupId) {
        return ResponseEntity.ok(splitService.listExpenses(SecurityUtils.currentUserId(), groupId));
    }

    @PostMapping("/groups/{groupId}/expenses")
    @Operation(summary = "Add a shared expense to a group")
    public ResponseEntity<SplitDtos.ExpenseResponse> addExpense(
        @PathVariable UUID groupId,
        @Valid @RequestBody SplitDtos.CreateExpenseRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(splitService.addExpense(SecurityUtils.currentUserId(), groupId, request));
    }

    @PostMapping("/expenses/{expenseId}/settle")
    @Operation(summary = "Mark a split expense as settled")
    public ResponseEntity<SplitDtos.ExpenseResponse> settleExpense(@PathVariable UUID expenseId) {
        return ResponseEntity.ok(splitService.settleExpense(SecurityUtils.currentUserId(), expenseId));
    }

    @PostMapping("/groups/{groupId}/settle-transfer")
    @Operation(summary = "Record a settlement payment between group members")
    public ResponseEntity<SplitDtos.GroupResponse> recordSettlement(
        @PathVariable UUID groupId,
        @Valid @RequestBody Phase6Dtos.RecordSettlementRequest request
    ) {
        return ResponseEntity.ok(splitService.recordSettlement(SecurityUtils.currentUserId(), groupId, request));
    }

    @DeleteMapping("/expenses/{expenseId}")
    @Operation(summary = "Delete a split expense")
    public ResponseEntity<Void> deleteExpense(@PathVariable UUID expenseId) {
        splitService.deleteExpense(SecurityUtils.currentUserId(), expenseId);
        return ResponseEntity.noContent().build();
    }
}
