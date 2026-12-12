package com.fintrack.dto.auth;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateProfileRequest(
    @Size(min = 2, max = 120, message = "Full name must be 2 to 120 characters")
    String fullName,

    @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO code")
    String defaultCurrency,

    @Pattern(regexp = "^(light|dark|system)$", message = "Theme must be light, dark, or system")
    String themePreference,

    @Pattern(regexp = "^(indigo|emerald|rose|amber|cyan|violet)$", message = "Invalid accent color")
    String accentColor,

    Boolean onboardingCompleted,

    @DecimalMin(value = "0.00", message = "Monthly budget limit must be non-negative")
    BigDecimal monthlyBudgetLimit
) {}
