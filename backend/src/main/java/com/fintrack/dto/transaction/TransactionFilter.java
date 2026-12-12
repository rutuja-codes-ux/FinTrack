package com.fintrack.dto.transaction;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TransactionFilter(
    String search,
    TransactionType type,
    UUID categoryId,
    UUID accountId,
    PaymentMethod paymentMethod,
    LocalDate startDate,
    LocalDate endDate,
    BigDecimal minAmount,
    BigDecimal maxAmount,
    boolean includeDeleted
) {}
