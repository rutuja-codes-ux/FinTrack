package com.fintrack.dto.budget;

import java.math.BigDecimal;
import java.util.UUID;

public record BudgetResponse(
    UUID id,
    UUID categoryId,
    String categoryName,
    String categoryIcon,
    String categoryColor,
    boolean overall,
    Integer month,
    Integer year,
    BigDecimal amountLimit,
    BigDecimal spentAmount,
    BigDecimal remainingAmount,
    double utilizationPercent,
    String status,
    boolean alert80Sent,
    boolean alert100Sent
) {}
