package com.fintrack.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.entity.SplitExpense;
import com.fintrack.domain.entity.SplitGroup;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.SplitExpenseRepository;
import com.fintrack.repository.SplitGroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Shared expense groups 2.0: equal/percent/exact splits, minimal-transfer settle-up suggestions,
 * UPI deep links, and settlement history.
 */
@Service
@RequiredArgsConstructor
public class SplitService {

    private final SplitGroupRepository splitGroupRepository;
    private final SplitExpenseRepository splitExpenseRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<SplitDtos.GroupResponse> listGroups(UUID userId) {
        return splitGroupRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
            .map(g -> toGroupResponse(g, splitExpenseRepository
                .findByGroupIdAndUserIdOrderByExpenseDateDescCreatedAtDesc(g.getId(), userId)))
            .toList();
    }

    @Transactional
    public SplitDtos.GroupResponse createGroup(UUID userId, SplitDtos.CreateGroupRequest request) {
        User user = userService.getUserOrThrow(userId);
        List<String> members = new ArrayList<>();
        members.add("You");
        request.members().stream()
            .map(String::trim)
            .filter(m -> !m.isEmpty() && !m.equalsIgnoreCase("You"))
            .distinct()
            .forEach(members::add);

        SplitGroup group = SplitGroup.builder()
            .user(user)
            .name(request.name().trim())
            .description(request.description())
            .currency(request.currency() != null ? request.currency().toUpperCase() : user.getDefaultCurrency())
            .membersJson(toJson(members))
            .settlementHistoryJson("[]")
            .build();

        return toGroupResponse(splitGroupRepository.save(group), List.of());
    }

    @Transactional
    public void deleteGroup(UUID userId, UUID groupId) {
        SplitGroup group = splitGroupRepository.findByIdAndUserId(groupId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Split group not found"));
        splitGroupRepository.delete(group);
    }

    @Transactional(readOnly = true)
    public List<SplitDtos.ExpenseResponse> listExpenses(UUID userId, UUID groupId) {
        splitGroupRepository.findByIdAndUserId(groupId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Split group not found"));
        return splitExpenseRepository
            .findByGroupIdAndUserIdOrderByExpenseDateDescCreatedAtDesc(groupId, userId)
            .stream()
            .map(this::toExpenseResponse)
            .toList();
    }

    @Transactional
    public SplitDtos.ExpenseResponse addExpense(UUID userId, UUID groupId, SplitDtos.CreateExpenseRequest request) {
        User user = userService.getUserOrThrow(userId);
        SplitGroup group = splitGroupRepository.findByIdAndUserId(groupId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Split group not found"));
        List<String> members = fromJson(group.getMembersJson(), new TypeReference<>() {});

        if (!members.contains(request.paidBy())) {
            throw new BadRequestException("Payer must be a member of the split group");
        }

        String mode = request.splitMode() != null ? request.splitMode().toUpperCase() : "EQUAL";
        List<SplitDtos.SplitShare> shares = new ArrayList<>();

        if ("PERCENT".equals(mode) && request.percentSplits() != null && !request.percentSplits().isEmpty()) {
            BigDecimal pctSum = request.percentSplits().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            if (pctSum.subtract(BigDecimal.valueOf(100)).abs().compareTo(new BigDecimal("0.2")) > 0) {
                throw new BadRequestException("Percentage splits must sum to 100%");
            }
            for (var entry : request.percentSplits().entrySet()) {
                BigDecimal owed = request.totalAmount()
                    .multiply(entry.getValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                shares.add(new SplitDtos.SplitShare(entry.getKey(), owed, entry.getKey().equals(request.paidBy())));
            }
        } else if (request.customSplits() != null && !request.customSplits().isEmpty()) {
            mode = "EXACT";
            BigDecimal sum = request.customSplits().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.subtract(request.totalAmount()).abs().compareTo(new BigDecimal("0.05")) > 0) {
                throw new BadRequestException("Custom split amounts must sum to total amount");
            }
            for (var entry : request.customSplits().entrySet()) {
                shares.add(new SplitDtos.SplitShare(
                    entry.getKey(),
                    entry.getValue().setScale(2, RoundingMode.HALF_UP),
                    entry.getKey().equals(request.paidBy())
                ));
            }
        } else {
            mode = "EQUAL";
            BigDecimal equalShare = request.totalAmount()
                .divide(BigDecimal.valueOf(members.size()), 2, RoundingMode.HALF_UP);
            BigDecimal running = BigDecimal.ZERO;
            for (int i = 0; i < members.size(); i++) {
                String member = members.get(i);
                BigDecimal owed = (i == members.size() - 1)
                    ? request.totalAmount().subtract(running)
                    : equalShare;
                running = running.add(owed);
                shares.add(new SplitDtos.SplitShare(member, owed, member.equals(request.paidBy())));
            }
        }

        SplitExpense expense = SplitExpense.builder()
            .user(user)
            .group(group)
            .description(request.description().trim())
            .totalAmount(request.totalAmount())
            .paidBy(request.paidBy())
            .expenseDate(request.expenseDate() != null ? request.expenseDate() : LocalDate.now())
            .splitsJson(toJson(shares))
            .splitMode(mode)
            .settled(false)
            .build();

        return toExpenseResponse(splitExpenseRepository.save(expense));
    }

    @Transactional
    public SplitDtos.ExpenseResponse settleExpense(UUID userId, UUID expenseId) {
        SplitExpense expense = splitExpenseRepository.findByIdAndUserId(expenseId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Split expense not found"));
        List<SplitDtos.SplitShare> updated = fromJson(expense.getSplitsJson(), new TypeReference<List<SplitDtos.SplitShare>>() {})
            .stream()
            .map(s -> new SplitDtos.SplitShare(s.member(), s.amountOwed(), true))
            .toList();
        expense.setSplitsJson(toJson(updated));
        expense.setSettled(true);
        return toExpenseResponse(splitExpenseRepository.save(expense));
    }

    @Transactional
    public SplitDtos.GroupResponse recordSettlement(UUID userId, UUID groupId, Phase6Dtos.RecordSettlementRequest req) {
        SplitGroup group = splitGroupRepository.findByIdAndUserId(groupId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Split group not found"));

        List<SplitDtos.SettlementRecord> history = group.getSettlementHistoryJson() != null
            ? fromJson(group.getSettlementHistoryJson(), new TypeReference<>() {})
            : new ArrayList<>();

        history.add(new SplitDtos.SettlementRecord(
            req.fromMember(), req.toMember(), req.amount().setScale(2, RoundingMode.HALF_UP),
            req.upiId(), Instant.now().toString()
        ));
        group.setSettlementHistoryJson(toJson(history));
        splitGroupRepository.save(group);

        return toGroupResponse(group, splitExpenseRepository
            .findByGroupIdAndUserIdOrderByExpenseDateDescCreatedAtDesc(groupId, userId));
    }

    @Transactional
    public void deleteExpense(UUID userId, UUID expenseId) {
        SplitExpense expense = splitExpenseRepository.findByIdAndUserId(expenseId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Split expense not found"));
        splitExpenseRepository.delete(expense);
    }

    private SplitDtos.GroupResponse toGroupResponse(SplitGroup group, List<SplitExpense> expenses) {
        List<String> members = fromJson(group.getMembersJson(), new TypeReference<>() {});
        Map<String, BigDecimal> netByMember = new LinkedHashMap<>();
        members.forEach(m -> netByMember.put(m, BigDecimal.ZERO));
        BigDecimal totalSpent = BigDecimal.ZERO;

        for (SplitExpense exp : expenses) {
            totalSpent = totalSpent.add(exp.getTotalAmount());
            if (exp.isSettled()) continue;

            List<SplitDtos.SplitShare> shares = fromJson(exp.getSplitsJson(), new TypeReference<>() {});
            for (SplitDtos.SplitShare share : shares) {
                if (share.settled() || share.member().equals(exp.getPaidBy())) continue;
                netByMember.merge(exp.getPaidBy(), share.amountOwed(), BigDecimal::add);
                netByMember.merge(share.member(), share.amountOwed().negate(), BigDecimal::add);
            }
        }

        List<SplitDtos.SettlementRecord> history = group.getSettlementHistoryJson() != null
            ? fromJson(group.getSettlementHistoryJson(), new TypeReference<>() {})
            : List.of();
        for (SplitDtos.SettlementRecord rec : history) {
            // Paying a settlement reduces debtor's negative balance (+amount) and creditor's positive balance (-amount)
            netByMember.merge(rec.fromMember(), rec.amount(), BigDecimal::add);
            netByMember.merge(rec.toMember(), rec.amount().negate(), BigDecimal::add);
        }

        List<SplitDtos.MemberBalance> balances = netByMember.entrySet().stream()
            .map(e -> new SplitDtos.MemberBalance(e.getKey(), e.getValue().setScale(2, RoundingMode.HALF_UP)))
            .toList();

        List<SplitDtos.SettleSuggestion> suggestions = computeMinimalSettlements(netByMember, group.getCurrency());

        return new SplitDtos.GroupResponse(
            group.getId(),
            group.getName(),
            group.getDescription(),
            group.getCurrency(),
            members,
            balances,
            totalSpent,
            suggestions,
            history
        );
    }

    /**
     * Greedy two-pointer debt simplification minimizing total number of settlement transfers.
     */
    private List<SplitDtos.SettleSuggestion> computeMinimalSettlements(Map<String, BigDecimal> netByMember, String currency) {
        record Entry(String member, BigDecimal amount) {}
        PriorityQueue<Entry> creditors = new PriorityQueue<>(Comparator.comparing(Entry::amount).reversed());
        PriorityQueue<Entry> debtors = new PriorityQueue<>(Comparator.comparing(Entry::amount).reversed());

        for (var e : netByMember.entrySet()) {
            BigDecimal val = e.getValue().setScale(2, RoundingMode.HALF_UP);
            if (val.compareTo(new BigDecimal("0.01")) > 0) {
                creditors.add(new Entry(e.getKey(), val));
            } else if (val.compareTo(new BigDecimal("-0.01")) < 0) {
                debtors.add(new Entry(e.getKey(), val.abs()));
            }
        }

        List<SplitDtos.SettleSuggestion> suggestions = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            Entry c = creditors.poll();
            Entry d = debtors.poll();
            BigDecimal transfer = c.amount().min(d.amount()).setScale(2, RoundingMode.HALF_UP);
            String upiLink = "upi://pay?pn=" + URLEncoder.encode(c.member(), StandardCharsets.UTF_8)
                + "&am=" + transfer.toPlainString()
                + "&cu=" + (currency != null ? currency : "INR");

            suggestions.add(new SplitDtos.SettleSuggestion(d.member(), c.member(), transfer, upiLink));

            BigDecimal cRem = c.amount().subtract(transfer);
            BigDecimal dRem = d.amount().subtract(transfer);
            if (cRem.compareTo(new BigDecimal("0.01")) > 0) creditors.add(new Entry(c.member(), cRem));
            if (dRem.compareTo(new BigDecimal("0.01")) > 0) debtors.add(new Entry(d.member(), dRem));
        }
        return suggestions;
    }

    private SplitDtos.ExpenseResponse toExpenseResponse(SplitExpense exp) {
        List<SplitDtos.SplitShare> shares = fromJson(exp.getSplitsJson(), new TypeReference<>() {});
        return new SplitDtos.ExpenseResponse(
            exp.getId(),
            exp.getGroup().getId(),
            exp.getDescription(),
            exp.getTotalAmount(),
            exp.getPaidBy(),
            exp.getExpenseDate(),
            shares,
            exp.isSettled()
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON serialization error", e);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> typeRef) {
        try {
            return objectMapper.readValue(json, typeRef);
        } catch (Exception e) {
            throw new IllegalStateException("JSON deserialization error", e);
        }
    }
}
