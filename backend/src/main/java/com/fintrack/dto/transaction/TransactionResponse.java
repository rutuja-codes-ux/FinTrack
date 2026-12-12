package com.fintrack.dto.transaction;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TransactionResponse(
    UUID id,
    UUID accountId,
    String accountName,
    UUID destinationAccountId,
    String destinationAccountName,
    UUID categoryId,
    String categoryName,
    String categoryIcon,
    String categoryColor,
    TransactionType type,
    BigDecimal amount,
    String currency,
    BigDecimal convertedAmount,
    PaymentMethod paymentMethod,
    LocalDate transactionDate,
    String merchant,
    String notes,
    List<String> tags,
    String receiptUrl,
    String taxTag,
    boolean encrypted,
    String encryptedNote,
    boolean deleted,
    Instant createdAt,
    Instant updatedAt
) {}
