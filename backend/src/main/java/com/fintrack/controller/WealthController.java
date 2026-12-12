package com.fintrack.controller;

import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.WealthAndDigestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wealth")
@RequiredArgsConstructor
@Tag(name = "Net Worth, Health Score & Digests", description = "Assets & liabilities net worth timeline, 0-100 health score, and weekly/monthly digests")
public class WealthController {

    private final WealthAndDigestService service;

    @GetMapping("/net-worth")
    @Operation(summary = "Get total net worth, assets, liabilities, and monthly timeline")
    public ResponseEntity<Phase5Dtos.NetWorthSummaryResponse> netWorth() {
        return ResponseEntity.ok(service.getNetWorth(SecurityUtils.currentUserId()));
    }

    @PostMapping("/assets")
    @Operation(summary = "Add an asset (cash, bank, investments, gold, property)")
    public ResponseEntity<Phase5Dtos.AssetResponse> addAsset(@Valid @RequestBody Phase5Dtos.AssetRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addAsset(SecurityUtils.currentUserId(), req));
    }

    @DeleteMapping("/assets/{id}")
    @Operation(summary = "Delete an asset")
    public ResponseEntity<Void> deleteAsset(@PathVariable UUID id) {
        service.deleteAsset(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/health-score")
    @Operation(summary = "Calculate 0-100 Financial Health Score with 5-factor breakdown")
    public ResponseEntity<Phase5Dtos.HealthScoreResponse> healthScore() {
        return ResponseEntity.ok(service.getHealthScore(SecurityUtils.currentUserId()));
    }

    @GetMapping("/digest")
    @Operation(summary = "Preview weekly or monthly smart financial digest")
    public ResponseEntity<Phase5Dtos.DigestResponse> digest(@RequestParam(defaultValue = "weekly") String period) {
        return ResponseEntity.ok(service.buildDigest(SecurityUtils.currentUserId(), period));
    }

    @PostMapping("/digest/deliver")
    @Operation(summary = "Deliver digest to notification center and email")
    public ResponseEntity<Phase5Dtos.DigestResponse> deliverDigest(@RequestParam(defaultValue = "weekly") String period) {
        return ResponseEntity.ok(service.deliverDigest(SecurityUtils.currentUserId(), period));
    }
}
