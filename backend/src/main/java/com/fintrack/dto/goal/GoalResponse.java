package com.fintrack.dto.goal;

import com.fintrack.domain.enums.GoalStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record GoalResponse(
    UUID id,
    String name,
    BigDecimal targetAmount,
    BigDecimal currentAmount,
    BigDecimal remainingAmount,
    double progressPercent,
    String currency,
    LocalDate targetDate,
    LocalDate projectedCompletionDate,
    BigDecimal monthlyRequired,
    String categoryLabel,
    String color,
    String icon,
    GoalStatus status,
    BigDecimal autoAllocatePercent,
    boolean emergencyFund,
    BigDecimal recommendedEmergencyTarget
) {}
