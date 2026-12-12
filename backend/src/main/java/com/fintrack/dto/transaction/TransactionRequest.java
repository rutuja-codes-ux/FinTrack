package com.fintrack.dto.transaction;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TransactionRequest(
    @NotNull(message = "Account is required")
    UUID accountId,

    UUID destinationAccountId,

    UUID categoryId,

    @NotNull(message = "Transaction type is required")
    TransactionType type,

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
    BigDecimal amount,

    @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO code")
    String currency,

    @NotNull(message = "Payment method is required")
    PaymentMethod paymentMethod,

    @NotNull(message = "Transaction date is required")
    LocalDate transactionDate,

    @Size(max = 120)
    String merchant,

    @Size(max = 2000)
    String notes,

    List<@Size(max = 40) String> tags,

    @Size(max = 30)
    String taxTag,

    Boolean encrypted,

    String encryptedNote
) {
    public TransactionRequest(
        UUID accountId,
        UUID destinationAccountId,
        UUID categoryId,
        TransactionType type,
        BigDecimal amount,
        String currency,
        PaymentMethod paymentMethod,
        LocalDate transactionDate,
        String merchant,
        String notes,
        List<String> tags
    ) {
        this(accountId, destinationAccountId, categoryId, type, amount, currency,
            paymentMethod, transactionDate, merchant, notes, tags, null, false, null);
    }
}
