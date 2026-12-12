package com.fintrack.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ReportDtos {

    private ReportDtos() {}

    public record ReportMetadata(
        String reportId,
        String reportType,
        String title,
        String subtitle,
        String userName,
        String currency,
        String periodLabel,
        LocalDate startDate,
        LocalDate endDate,
        Instant generatedAt,
        String methodology
    ) {}

    public record KpiCard(
        String id,
        String label,
        BigDecimal numericValue,
        String formattedValue,
        Double deltaPercent,
        String deltaDirection,
        boolean favorable,
        String subtitle
    ) {}

    public record ChartPoint(
        String label,
        BigDecimal value,
        BigDecimal secondaryValue,
        BigDecimal targetValue,
        String color,
        String categoryId,
        String drillFilter
    ) {}

    public record ChartSeriesData(
        String id,
        String title,
        String chartType,
        List<ChartPoint> points
    ) {}

    public record TableRow(
        List<String> cells,
        boolean subtotalRow,
        String drillFilter
    ) {}

    public record ReportTable(
        String id,
        String title,
        List<String> columns,
        List<TableRow> rows,
        List<String> totals
    ) {}

    public record TransactionRowSummary(
        UUID id,
        LocalDate date,
        String merchant,
        String categoryName,
        String accountName,
        String type,
        BigDecimal amount,
        String currency
    ) {}

    public record MerchantSummary(
        String merchant,
        long transactionCount,
        BigDecimal totalAmount,
        BigDecimal averageTicket
    ) {}

    public record ReportSection(
        String id,
        String title,
        List<String> insights,
        List<ChartSeriesData> charts,
        List<ReportTable> tables
    ) {}

    public record ReportResponse(
        ReportMetadata metadata,
        List<KpiCard> kpis,
        List<String> plainEnglishInsights,
        List<ReportSection> sections,
        List<ChartSeriesData> charts,
        List<ReportTable> tables,
        List<String> observations,
        List<TransactionRowSummary> topTransactions,
        List<MerchantSummary> topMerchants
    ) {}

    public record ReportFilterRequest(
        String reportType,
        LocalDate startDate,
        LocalDate endDate,
        boolean comparePrevious,
        UUID categoryId,
        List<UUID> accountIds,
        List<UUID> categoryIds,
        List<String> tags,
        List<String> metrics,
        List<String> chartTypes,
        String customTitle
    ) {}

    public record SaveTemplateRequest(
        @NotBlank String name,
        String description,
        @NotBlank String reportType,
        @NotNull Map<String, Object> config,
        Boolean favorite
    ) {}

    public record TemplateResponse(
        UUID id,
        String name,
        String description,
        String reportType,
        Map<String, Object> config,
        boolean favorite,
        Instant lastGeneratedAt,
        Instant updatedAt
    ) {}

    public record CreateScheduleRequest(
        UUID templateId,
        @NotBlank String title,
        @NotBlank String reportType,
        @NotBlank String frequency,
        String exportFormat,
        String recipientEmail,
        LocalDate nextRunDate
    ) {}

    public record ScheduleResponse(
        UUID id,
        UUID templateId,
        String title,
        String reportType,
        String frequency,
        String exportFormat,
        String recipientEmail,
        LocalDate nextRunDate,
        boolean active,
        Instant lastSentAt
    ) {}

    public record ShareLinkResponse(
        String token,
        String reportType,
        String title,
        Instant expiresAt
    ) {}
}
