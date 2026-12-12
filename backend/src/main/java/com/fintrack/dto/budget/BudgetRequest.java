package com.fintrack.dto.budget;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record BudgetRequest(
    UUID categoryId,

    @NotNull(message = "Month is required")
    @Min(1) @Max(12)
    Integer month,

    @NotNull(message = "Year is required")
    @Min(2000) @Max(2100)
    Integer year,

    @NotNull(message = "Budget limit is required")
    @DecimalMin(value = "1.00", message = "Budget limit must be at least 1.00")
    BigDecimal amountLimit
) {}
