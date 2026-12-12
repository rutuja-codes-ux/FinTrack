package com.fintrack.controller;

import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.dto.goal.GoalContributionRequest;
import com.fintrack.dto.goal.GoalRequest;
import com.fintrack.dto.goal.GoalResponse;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.GoalService;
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
@RequestMapping("/api/v1/goals")
@RequiredArgsConstructor
@Tag(name = "Savings Goals", description = "Track savings targets, contributions, and projected completion dates")
public class GoalController {

    private final GoalService goalService;

    @GetMapping
    @Operation(summary = "List savings goals")
    public ResponseEntity<List<GoalResponse>> list() {
        return ResponseEntity.ok(goalService.list(SecurityUtils.currentUserId()));
    }

    @PostMapping
    @Operation(summary = "Create a savings goal")
    public ResponseEntity<GoalResponse> create(@Valid @RequestBody GoalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(goalService.create(SecurityUtils.currentUserId(), request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a savings goal")
    public ResponseEntity<GoalResponse> update(@PathVariable UUID id, @Valid @RequestBody GoalRequest request) {
        return ResponseEntity.ok(goalService.update(SecurityUtils.currentUserId(), id, request));
    }

    @PostMapping("/{id}/contribute")
    @Operation(summary = "Add a contribution to a savings goal")
    public ResponseEntity<GoalResponse> contribute(
        @PathVariable UUID id,
        @Valid @RequestBody GoalContributionRequest request
    ) {
        return ResponseEntity.ok(goalService.contribute(SecurityUtils.currentUserId(), id, request));
    }

    @PostMapping("/{id}/what-if")
    @Operation(summary = "Run a What-If savings acceleration simulation on a goal")
    public ResponseEntity<Phase5Dtos.WhatIfResponse> whatIf(
        @PathVariable UUID id,
        @RequestBody Phase5Dtos.WhatIfRequest request
    ) {
        return ResponseEntity.ok(goalService.simulateWhatIf(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a savings goal")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        goalService.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
