package com.fintrack.controller;

import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.BillAndSubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
@Tag(name = "Subscription Detector", description = "Auto-detect recurring subscriptions, price hikes, duplicates, and cancel rules")
public class SubscriptionController {

    private final BillAndSubscriptionService service;

    @GetMapping("/detect")
    @Operation(summary = "Detect recurring subscriptions and compute monthly/annual spend")
    public ResponseEntity<Phase4Dtos.SubscriptionSummaryResponse> detect() {
        return ResponseEntity.ok(service.detectSubscriptions(SecurityUtils.currentUserId()));
    }

    @PostMapping("/{ruleId}/cancel")
    @Operation(summary = "One-tap mark subscription rule as cancelled")
    public ResponseEntity<Void> cancel(@PathVariable UUID ruleId) {
        service.cancelSubscription(SecurityUtils.currentUserId(), ruleId);
        return ResponseEntity.noContent().build();
    }
}
