package com.fintrack.dto.split;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SplitDtos {

    private SplitDtos() {}

    public record CreateGroupRequest(
        @NotBlank String name,
        String description,
        String currency,
        @NotEmpty List<String> members
    ) {}

    public record MemberBalance(
        String member,
        BigDecimal netBalance
    ) {}

    public record SettleSuggestion(
        String fromMember,
        String toMember,
        BigDecimal amount,
        String upiDeepLink
    ) {}

    public record SettlementRecord(
        String fromMember,
        String toMember,
        BigDecimal amount,
        String upiId,
        String settledAt
    ) {}

    public record GroupResponse(
        UUID id,
        String name,
        String description,
        String currency,
        List<String> members,
        List<MemberBalance> balances,
        BigDecimal totalSpent,
        List<SettleSuggestion> suggestions,
        List<SettlementRecord> settlementHistory
    ) {}

    public record SplitShare(
        String member,
        BigDecimal amountOwed,
        boolean settled
    ) {}

    public record CreateExpenseRequest(
        @NotBlank String description,
        @NotNull @DecimalMin("0.01") BigDecimal totalAmount,
        @NotBlank String paidBy,
        LocalDate expenseDate,
        String splitMode,
        Map<String, BigDecimal> customSplits,
        Map<String, BigDecimal> percentSplits
    ) {
        public CreateExpenseRequest(
            String description,
            BigDecimal totalAmount,
            String paidBy,
            LocalDate expenseDate,
            Map<String, BigDecimal> customSplits
        ) {
            this(description, totalAmount, paidBy, expenseDate, customSplits != null ? "EXACT" : "EQUAL", customSplits, null);
        }
    }

    public record ExpenseResponse(
        UUID id,
        UUID groupId,
        String description,
        BigDecimal totalAmount,
        String paidBy,
        LocalDate expenseDate,
        List<SplitShare> splits,
        boolean settled
    ) {}
}
