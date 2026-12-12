package com.fintrack.dto.analytics;

import java.math.BigDecimal;

public record SafeToSpendResponse(
    String currency,
    BigDecimal monthlyIncome,
    BigDecimal fixedBillsRemaining,
    BigDecimal savingsAllocation,
    BigDecimal spentThisMonth,
    BigDecimal spentToday,
    int daysLeftInMonth,
    BigDecimal dailySafeToSpend,
    BigDecimal dailyRemainingToday,
    double todaySpendRatio,
    String status
) {}
