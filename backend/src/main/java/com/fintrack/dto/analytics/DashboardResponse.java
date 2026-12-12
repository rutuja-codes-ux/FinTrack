package com.fintrack.dto.analytics;

import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.dto.transaction.TransactionResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record DashboardResponse(
    String currency,
    BigDecimal netBalance,
    BigDecimal monthlyIncome,
    BigDecimal monthlyExpense,
    BigDecimal monthlySavings,
    double savingsRate,
    List<CategorySpendItem> categoryBreakdown,
    List<MonthlyTrendItem> monthlyTrend,
    List<BudgetResponse> budgetStatus,
    List<TransactionResponse> recentTransactions,
    List<SmartInsight> insights
) {
    public record CategorySpendItem(
        UUID categoryId,
        String categoryName,
        String color,
        String icon,
        BigDecimal amount,
        double percentage
    ) {}

    public record MonthlyTrendItem(
        String label,
        int year,
        int month,
        BigDecimal income,
        BigDecimal expense,
        BigDecimal savings
    ) {}

    public record SmartInsight(
        String id,
        String severity,
        String title,
        String description,
        String metric
    ) {}
}
