package com.fintrack.dto.recurring;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record RecurringRuleRequest(
    @NotNull(message = "Account is required")
    UUID accountId,

    UUID categoryId,

    @NotBlank(message = "Title is required")
    @Size(max = 120)
    String title,

    @NotNull(message = "Transaction type is required")
    TransactionType type,

    @NotNull(message = "Amount is required")
    @DecimalMin("0.01")
    BigDecimal amount,

    String currency,

    @NotNull(message = "Payment method is required")
    PaymentMethod paymentMethod,

    @NotNull(message = "Frequency is required")
    RecurrenceFrequency frequency,

    @NotNull(message = "Next due date is required")
    LocalDate nextDueDate,

    LocalDate endDate,
    Boolean autoCreate,
    Boolean active,
    String notes
) {}
