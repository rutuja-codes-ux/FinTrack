package com.fintrack.dto.goal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GoalRequest(
    @NotBlank(message = "Goal name is required")
    @Size(max = 120)
    String name,

    @NotNull(message = "Target amount is required")
    @DecimalMin("1.00")
    BigDecimal targetAmount,

    BigDecimal currentAmount,
    String currency,

    @NotNull(message = "Target date is required")
    LocalDate targetDate,

    String categoryLabel,
    String color,
    String icon,
    BigDecimal autoAllocatePercent,
    Boolean emergencyFund
) {
    public GoalRequest(
        String name,
        BigDecimal targetAmount,
        BigDecimal currentAmount,
        String currency,
        LocalDate targetDate,
        String categoryLabel,
        String color,
        String icon
    ) {
        this(name, targetAmount, currentAmount, currency, targetDate, categoryLabel, color, icon, BigDecimal.ZERO, false);
    }
}
