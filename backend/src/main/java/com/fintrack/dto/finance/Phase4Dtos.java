package com.fintrack.dto.finance;

import com.fintrack.domain.enums.RecurrenceFrequency;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Phase4Dtos {

    private Phase4Dtos() {}

    public record BillRequest(
        @NotNull UUID accountId,
        UUID categoryId,
        @NotBlank String title,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        String currency,
        @NotNull RecurrenceFrequency frequency,
        @NotNull LocalDate nextDueDate,
        String notes
    ) {}

    public record BillResponse(
        UUID id,
        String title,
        BigDecimal amount,
        String currency,
        RecurrenceFrequency frequency,
        LocalDate nextDueDate,
        LocalDate lastExecutedDate,
        long daysUntilDue,
        String dueStatus,
        UUID accountId,
        String accountName,
        String categoryName,
        String categoryColor,
        boolean active
    ) {}

    public record SubscriptionItem(
        UUID ruleId,
        String merchant,
        BigDecimal monthlyCost,
        BigDecimal annualCost,
        String currency,
        String frequency,
        LocalDate lastChargedDate,
        LocalDate nextExpectedDate,
        boolean priceHiked,
        BigDecimal previousAmount,
        boolean duplicateSuspected,
        boolean active,
        String status
    ) {}

    public record SubscriptionSummaryResponse(
        String currency,
        BigDecimal totalMonthlyCost,
        BigDecimal totalAnnualCost,
        int activeCount,
        List<SubscriptionItem> items
    ) {}

    public record CreditCardRequest(
        @NotBlank String name,
        @NotBlank @Pattern(regexp = "^\\d{4}$", message = "Last four digits must be 4 numbers") String lastFour,
        @NotNull @DecimalMin("1.00") BigDecimal creditLimit,
        @NotNull @DecimalMin("0.00") BigDecimal currentBalance,
        BigDecimal statementBalance,
        BigDecimal minimumDue,
        @NotNull @Min(1) @Max(31) Integer billingCycleDay,
        @NotNull @Min(1) @Max(31) Integer dueDay,
        String currency,
        String color,
        UUID accountId
    ) {}

    public record CreditCardResponse(
        UUID id,
        String name,
        String lastFour,
        BigDecimal creditLimit,
        BigDecimal currentBalance,
        BigDecimal statementBalance,
        BigDecimal minimumDue,
        double utilizationPercent,
        Integer billingCycleDay,
        Integer dueDay,
        LocalDate nextDueDate,
        long daysToDue,
        boolean minDueAlert,
        String currency,
        String color
    ) {}

    public record CardPaymentRequest(
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        UUID sourceAccountId
    ) {}

    public record LoanRequest(
        @NotBlank String name,
        String lender,
        @NotNull @DecimalMin("1.00") BigDecimal principalAmount,
        BigDecimal remainingPrincipal,
        @NotNull @DecimalMin("0.00") BigDecimal annualInterestRate,
        @NotNull @Min(1) @Max(480) Integer tenureMonths,
        BigDecimal emiAmount,
        LocalDate startDate,
        LocalDate nextDueDate,
        String currency
    ) {}

    public record AmortizationRow(
        int monthIndex,
        LocalDate dueDate,
        BigDecimal emi,
        BigDecimal principalPaid,
        BigDecimal interestPaid,
        BigDecimal closingBalance
    ) {}

    public record LoanResponse(
        UUID id,
        String name,
        String lender,
        BigDecimal principalAmount,
        BigDecimal remainingPrincipal,
        BigDecimal annualInterestRate,
        Integer tenureMonths,
        BigDecimal emiAmount,
        LocalDate startDate,
        LocalDate nextDueDate,
        String currency,
        String status,
        double paidPercent,
        List<AmortizationRow> schedulePreview
    ) {}

    public record PrepaymentSimulationResponse(
        BigDecimal baseTotalInterest,
        BigDecimal newTotalInterest,
        BigDecimal interestSaved,
        int baseMonthsRemaining,
        int newMonthsRemaining,
        int monthsSaved
    ) {}
}
