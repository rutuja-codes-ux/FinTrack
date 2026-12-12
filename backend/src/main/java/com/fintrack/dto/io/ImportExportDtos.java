package com.fintrack.dto.io;

import com.fintrack.domain.enums.TransactionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ImportExportDtos {

    private ImportExportDtos() {}

    public record CategorizationRuleRequest(
        @NotBlank String keyword,
        @NotNull UUID categoryId
    ) {}

    public record CategorizationRuleResponse(
        UUID id,
        String keyword,
        UUID categoryId,
        String categoryName
    ) {}

    public record CsvPreviewRow(
        int rowIndex,
        LocalDate date,
        String description,
        BigDecimal amount,
        TransactionType type,
        UUID suggestedCategoryId,
        String suggestedCategoryName
    ) {}

    public record CsvImportRow(
        @NotNull LocalDate date,
        @NotBlank String description,
        @NotNull BigDecimal amount,
        @NotNull TransactionType type,
        @NotNull UUID categoryId
    ) {}

    public record CsvConfirmImportRequest(
        @NotNull UUID accountId,
        @NotEmpty List<CsvImportRow> rows
    ) {}
}
