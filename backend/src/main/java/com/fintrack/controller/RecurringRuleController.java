package com.fintrack.controller;

import com.fintrack.dto.recurring.RecurringRuleRequest;
import com.fintrack.dto.recurring.RecurringRuleResponse;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.RecurringRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/recurring")
@RequiredArgsConstructor
@Tag(name = "Recurring Transactions", description = "Automated recurring income/expense schedules and reminders")
public class RecurringRuleController {

    private final RecurringRuleService recurringRuleService;

    @GetMapping
    @Operation(summary = "List recurring transaction rules")
    public ResponseEntity<List<RecurringRuleResponse>> list() {
        return ResponseEntity.ok(recurringRuleService.list(SecurityUtils.currentUserId()));
    }

    @GetMapping("/upcoming")
    @Operation(summary = "List recurring bills/income due within the next N days")
    public ResponseEntity<List<RecurringRuleResponse>> upcoming(@RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(recurringRuleService.listUpcoming(SecurityUtils.currentUserId(), days));
    }

    @PostMapping
    @Operation(summary = "Create a recurring rule")
    public ResponseEntity<RecurringRuleResponse> create(@Valid @RequestBody RecurringRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(recurringRuleService.create(SecurityUtils.currentUserId(), request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a recurring rule")
    public ResponseEntity<RecurringRuleResponse> update(
        @PathVariable UUID id,
        @Valid @RequestBody RecurringRuleRequest request
    ) {
        return ResponseEntity.ok(recurringRuleService.update(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a recurring rule")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        recurringRuleService.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/run-due")
    @Operation(summary = "Execute all due recurring rules for the authenticated user immediately")
    public ResponseEntity<Map<String, Integer>> runDue() {
        int processed = recurringRuleService.processDueRulesForUser(SecurityUtils.currentUserId());
        return ResponseEntity.ok(Map.of("processed", processed));
    }
}
