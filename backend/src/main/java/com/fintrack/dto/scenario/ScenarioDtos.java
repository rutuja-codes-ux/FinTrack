package com.fintrack.dto.scenario;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class ScenarioDtos {

    private ScenarioDtos() {}

    public record SimulateRequest(
        @NotBlank String scenarioType,
        UUID categoryId,
        UUID goalId,
        UUID loanId,
        @DecimalMin("0") @DecimalMax("95") BigDecimal cutPercent,
        @DecimalMin("0") @DecimalMax("100000000") BigDecimal extraMonthlyAmount,
        @DecimalMin("0") @DecimalMax("100000000") BigDecimal lumpSumAmount,
        String customName
    ) {}

    public record SimulationResult(
        String scenarioType,
        String currency,
        boolean insufficientData,
        long historyDays,
        String missingDataMessage,
        boolean isProjection,
        String assumptions,
        BigDecimal beforeMonthlyValue,
        BigDecimal afterMonthlyValue,
        BigDecimal monthlyImpact,
        BigDecimal annualImpact,
        Integer beforeMonths,
        Integer afterMonths,
        Integer monthsSaved,
        BigDecimal totalInterestSaved,
        String plainEnglishSummary,
        UUID targetCategoryId,
        BigDecimal suggestedCategoryBudgetLimit,
        UUID targetGoalId
    ) {}

    public record SaveScenarioRequest(
        @NotBlank String name,
        SimulateRequest config
    ) {}

    public record SavedScenarioResponse(
        UUID id,
        String name,
        String scenarioType,
        SimulateRequest config,
        SimulationResult result,
        Instant updatedAt
    ) {}
}
