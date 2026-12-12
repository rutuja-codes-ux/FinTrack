package com.fintrack.dto.smart;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class SmartDtos {

    private SmartDtos() {}

    public record ParseTextRequest(
        @NotBlank(message = "Text input is required")
        String text
    ) {}

    public record ParsedTransactionDraft(
        TransactionType type,
        BigDecimal amount,
        String merchant,
        String person,
        UUID categoryId,
        String categoryName,
        UUID accountId,
        String accountName,
        PaymentMethod paymentMethod,
        LocalDate transactionDate,
        String notes,
        double confidence,
        String parserSource
    ) {}

    public record LearnMerchantRequest(
        @NotBlank String merchant,
        @NotNull UUID categoryId
    ) {}

    public record MerchantMappingResponse(
        UUID id,
        String merchantKey,
        UUID categoryId,
        String categoryName
    ) {}
}
