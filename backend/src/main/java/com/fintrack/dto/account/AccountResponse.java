package com.fintrack.dto.account;

import com.fintrack.domain.enums.AccountType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
    UUID id,
    String name,
    AccountType type,
    BigDecimal balance,
    BigDecimal convertedBalance,
    String currency,
    String color,
    String icon,
    boolean isDefault,
    boolean archived,
    Instant createdAt
) {}
