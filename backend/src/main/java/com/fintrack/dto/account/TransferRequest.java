package com.fintrack.dto.account;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record TransferRequest(
    @NotNull(message = "Source account is required")
    UUID fromAccountId,

    @NotNull(message = "Destination account is required")
    UUID toAccountId,

    @NotNull(message = "Transfer amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
    BigDecimal amount,

    LocalDate transactionDate,

    @Size(max = 500)
    String notes
) {}
