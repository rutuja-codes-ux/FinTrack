package com.fintrack.dto.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SpendingAnalyticsResponse(
    String currency,
    int month,
    int year,
    MonthComparison monthOverMonth,
    List<CategoryComparison> categoryComparisons,
    List<DailySpendPoint> dailyHeatmap,
    List<WeekdaySpendPoint> weekdayBreakdown,
    List<CategoryTrendSeries> categoryTrends,
    SpendForecast monthEndForecast,
    List<DashboardResponse.SmartInsight> smartInsights
) {
    public record MonthComparison(
        BigDecimal currentIncome,
        BigDecimal previousIncome,
        double incomeChangePercent,
        BigDecimal currentExpense,
        BigDecimal previousExpense,
        double expenseChangePercent
    ) {}

    public record CategoryComparison(
        String categoryName,
        String color,
        BigDecimal currentAmount,
        BigDecimal previousAmount,
        double changePercent
    ) {}

    public record DailySpendPoint(
        LocalDate date,
        BigDecimal amount,
        int transactionCount
    ) {}

    public record WeekdaySpendPoint(
        String day,
        BigDecimal amount
    ) {}

    public record CategoryTrendSeries(
        String categoryName,
        String color,
        List<MonthlyValue> points
    ) {}

    public record MonthlyValue(
        String label,
        BigDecimal amount
    ) {}

    public record SpendForecast(
        BigDecimal currentSpend,
        int daysElapsed,
        int daysInMonth,
        BigDecimal dailyAverage,
        BigDecimal projectedMonthEndSpend,
        BigDecimal overallBudgetLimit,
        BigDecimal projectedVariance
    ) {}
}
