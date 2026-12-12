package com.fintrack.dto.finance;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class Phase5Dtos {

    private Phase5Dtos() {}

    public record AssetRequest(
        @NotBlank String name,
        @NotBlank String assetType,
        @NotNull @DecimalMin("0.00") BigDecimal currentValue,
        String currency,
        String notes
    ) {}

    public record AssetResponse(
        UUID id,
        String name,
        String assetType,
        BigDecimal currentValue,
        BigDecimal convertedValue,
        String currency,
        String notes
    ) {}

    public record NetWorthPoint(
        String label,
        int month,
        int year,
        BigDecimal totalAssets,
        BigDecimal totalLiabilities,
        BigDecimal netWorth
    ) {}

    public record NetWorthSummaryResponse(
        String currency,
        BigDecimal accountsTotal,
        BigDecimal assetsTotal,
        BigDecimal totalAssets,
        BigDecimal cardsDebt,
        BigDecimal loansDebt,
        BigDecimal totalLiabilities,
        BigDecimal netWorth,
        List<AssetResponse> assets,
        List<NetWorthPoint> timeline
    ) {}

    public record HealthFactor(
        String name,
        int score,
        int maxScore,
        String status,
        String tip
    ) {}

    public record HealthScoreResponse(
        int score,
        String grade,
        double emergencyMonthsCovered,
        BigDecimal recommendedEmergencyFund,
        List<HealthFactor> factors
    ) {}

    public record WhatIfRequest(
        UUID cutCategoryId,
        double cutPercent,
        BigDecimal extraMonthlyContribution
    ) {}

    public record WhatIfResponse(
        String goalName,
        BigDecimal remainingAmount,
        BigDecimal monthlyBoost,
        int currentMonthsToGoal,
        int newMonthsToGoal,
        int monthsSooner,
        String summary
    ) {}

    public record DigestResponse(
        String period,
        String currency,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal netSaved,
        List<String> wins,
        List<String> warnings,
        List<Phase4Dtos.BillResponse> upcomingBills
    ) {}
}
