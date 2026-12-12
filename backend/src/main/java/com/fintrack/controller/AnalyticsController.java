package com.fintrack.controller;

import com.fintrack.dto.analytics.DashboardResponse;
import com.fintrack.dto.analytics.SafeToSpendResponse;
import com.fintrack.dto.analytics.SpendingAnalyticsResponse;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Tag(name = "Analytics & Dashboard", description = "Dashboard summary, spending trends, forecasts, and smart insights")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/dashboard")
    @Operation(summary = "Get aggregated dashboard summary for a given month and year")
    public ResponseEntity<DashboardResponse> dashboard(
        @RequestParam(required = false) Integer month,
        @RequestParam(required = false) Integer year
    ) {
        LocalDate now = LocalDate.now();
        int m = month != null ? month : now.getMonthValue();
        int y = year != null ? year : now.getYear();
        return ResponseEntity.ok(analyticsService.getDashboard(SecurityUtils.currentUserId(), m, y));
    }

    @GetMapping("/spending")
    @Operation(summary = "Get detailed spending analytics, heatmaps, MoM comparisons, and forecasts")
    public ResponseEntity<SpendingAnalyticsResponse> spending(
        @RequestParam(required = false) Integer month,
        @RequestParam(required = false) Integer year
    ) {
        LocalDate now = LocalDate.now();
        int m = month != null ? month : now.getMonthValue();
        int y = year != null ? year : now.getYear();
        return ResponseEntity.ok(analyticsService.getSpendingAnalytics(SecurityUtils.currentUserId(), m, y));
    }

    @GetMapping("/safe-to-spend")
    @Operation(summary = "Compute live daily Safe-to-Spend allowance and today's spending ratio")
    public ResponseEntity<SafeToSpendResponse> safeToSpend() {
        return ResponseEntity.ok(analyticsService.getSafeToSpend(SecurityUtils.currentUserId()));
    }
}
