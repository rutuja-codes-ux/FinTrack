package com.fintrack.dto.auth;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record UserProfileResponse(
    UUID id,
    String email,
    String fullName,
    String defaultCurrency,
    String themePreference,
    String accentColor,
    boolean onboardingCompleted,
    BigDecimal monthlyBudgetLimit,
    boolean isGuest,
    Instant guestExpiresAt,
    Instant createdAt
) {}
