package com.fintrack.dto.recurring;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record RecurringRuleResponse(
    UUID id,
    UUID accountId,
    String accountName,
    UUID categoryId,
    String categoryName,
    String categoryColor,
    String title,
    TransactionType type,
    BigDecimal amount,
    String currency,
    PaymentMethod paymentMethod,
    RecurrenceFrequency frequency,
    LocalDate nextDueDate,
    LocalDate endDate,
    LocalDate lastExecutedDate,
    boolean active,
    boolean autoCreate,
    String notes
) {}
