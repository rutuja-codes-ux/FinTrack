package com.fintrack.dto.goal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record GoalContributionRequest(
    @NotNull(message = "Contribution amount is required")
    @DecimalMin("0.01")
    BigDecimal amount,

    UUID sourceAccountId
) {}
