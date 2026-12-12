package com.fintrack.service;

import com.fintrack.domain.entity.Account;
import com.fintrack.domain.entity.Goal;
import com.fintrack.domain.entity.Transaction;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.GoalStatus;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.dto.goal.GoalContributionRequest;
import com.fintrack.dto.goal.GoalRequest;
import com.fintrack.dto.goal.GoalResponse;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.GoalRepository;
import com.fintrack.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GoalService {

    private final GoalRepository goalRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final AccountService accountService;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public List<GoalResponse> list(UUID userId) {
        return goalRepository.findByUserIdOrderByTargetDateAsc(userId).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public GoalResponse create(UUID userId, GoalRequest request) {
        User user = userService.getUserOrThrow(userId);
        BigDecimal initial = request.currentAmount() != null ? request.currentAmount() : BigDecimal.ZERO;
        GoalStatus status = initial.compareTo(request.targetAmount()) >= 0 ? GoalStatus.COMPLETED : GoalStatus.ACTIVE;

        Goal goal = Goal.builder()
            .user(user)
            .name(request.name().trim())
            .targetAmount(request.targetAmount())
            .currentAmount(initial)
            .currency(request.currency() != null ? request.currency().toUpperCase() : user.getDefaultCurrency())
            .targetDate(request.targetDate())
            .categoryLabel(request.categoryLabel())
            .color(request.color() != null && !request.color().isBlank() ? request.color() : "#10B981")
            .icon(request.icon() != null && !request.icon().isBlank() ? request.icon() : "target")
            .status(status)
            .autoAllocatePercent(request.autoAllocatePercent() != null ? request.autoAllocatePercent() : BigDecimal.ZERO)
            .emergencyFund(Boolean.TRUE.equals(request.emergencyFund()))
            .build();

        return toResponse(goalRepository.save(goal));
    }

    @Transactional
    public GoalResponse update(UUID userId, UUID id, GoalRequest request) {
        Goal goal = goalRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Goal not found"));

        goal.setName(request.name().trim());
        goal.setTargetAmount(request.targetAmount());
        if (request.currentAmount() != null) {
            goal.setCurrentAmount(request.currentAmount());
        }
        if (request.currency() != null) {
            goal.setCurrency(request.currency().toUpperCase());
        }
        goal.setTargetDate(request.targetDate());
        goal.setCategoryLabel(request.categoryLabel());
        if (request.color() != null) goal.setColor(request.color());
        if (request.icon() != null) goal.setIcon(request.icon());
        if (request.autoAllocatePercent() != null) goal.setAutoAllocatePercent(request.autoAllocatePercent());
        if (request.emergencyFund() != null) goal.setEmergencyFund(request.emergencyFund());

        if (goal.getCurrentAmount().compareTo(goal.getTargetAmount()) >= 0) {
            goal.setStatus(GoalStatus.COMPLETED);
        } else if (goal.getStatus() == GoalStatus.COMPLETED) {
            goal.setStatus(GoalStatus.ACTIVE);
        }

        return toResponse(goalRepository.save(goal));
    }

    @Transactional
    public GoalResponse contribute(UUID userId, UUID id, GoalContributionRequest request) {
        Goal goal = goalRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Goal not found"));

        if (request.sourceAccountId() != null) {
            Account account = accountService.getOwnedAccountOrThrow(userId, request.sourceAccountId());
            BigDecimal debit = currencyService.convert(request.amount(), goal.getCurrency(), account.getCurrency());
            account.setBalance(account.getBalance().subtract(debit));
            accountRepository.save(account);
        }

        boolean wasCompleted = goal.getStatus() == GoalStatus.COMPLETED;
        goal.setCurrentAmount(goal.getCurrentAmount().add(request.amount()));
        if (goal.getCurrentAmount().compareTo(goal.getTargetAmount()) >= 0) {
            goal.setStatus(GoalStatus.COMPLETED);
            if (!wasCompleted) {
                notificationService.notify(
                    goal.getUser(),
                    NotificationType.GOAL_MILESTONE,
                    "Goal Reached: " + goal.getName(),
                    "Congratulations! You reached your savings goal of " + goal.getTargetAmount() + " " + goal.getCurrency(),
                    goal.getId()
                );
            }
        }

        return toResponse(goalRepository.save(goal));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Goal goal = goalRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Goal not found"));
        goalRepository.delete(goal);
    }

    @Transactional
    public void autoAllocateFromIncome(UUID userId, BigDecimal incomeAmount, String incomeCurrency) {
        if (incomeAmount == null || incomeAmount.compareTo(BigDecimal.ZERO) <= 0) return;
        for (Goal g : goalRepository.findByUserIdOrderByTargetDateAsc(userId)) {
            if (g.getStatus() == GoalStatus.ACTIVE && g.getAutoAllocatePercent() != null
                && g.getAutoAllocatePercent().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal portion = incomeAmount.multiply(g.getAutoAllocatePercent())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal inGoalCurr = currencyService.convert(portion, incomeCurrency, g.getCurrency());
                g.setCurrentAmount(g.getCurrentAmount().add(inGoalCurr));
                if (g.getCurrentAmount().compareTo(g.getTargetAmount()) >= 0) {
                    g.setStatus(GoalStatus.COMPLETED);
                }
                goalRepository.save(g);
            }
        }
    }

    @Transactional(readOnly = true)
    public Phase5Dtos.WhatIfResponse simulateWhatIf(UUID userId, UUID goalId, Phase5Dtos.WhatIfRequest req) {
        Goal goal = goalRepository.findByIdAndUserId(goalId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Goal not found"));
        BigDecimal remaining = goal.getTargetAmount().subtract(goal.getCurrentAmount()).max(BigDecimal.ZERO);

        LocalDate today = LocalDate.now();
        int currentMonths = (int) Math.max(1, ChronoUnit.MONTHS.between(today.withDayOfMonth(1), goal.getTargetDate().withDayOfMonth(1)));
        BigDecimal baseMonthly = remaining.divide(BigDecimal.valueOf(currentMonths), 2, RoundingMode.HALF_UP).max(BigDecimal.ONE);

        BigDecimal categorySavings = BigDecimal.ZERO;
        if (req.cutCategoryId() != null && req.cutPercent() > 0) {
            LocalDate start = today.minusMonths(1);
            BigDecimal catSpend = transactionRepository.sumExpensesByPeriodAndCategory(userId, start, today, req.cutCategoryId());
            categorySavings = catSpend.multiply(BigDecimal.valueOf(req.cutPercent()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }

        BigDecimal extra = req.extraMonthlyContribution() != null ? req.extraMonthlyContribution() : BigDecimal.ZERO;
        BigDecimal boost = categorySavings.add(extra);
        BigDecimal newMonthly = baseMonthly.add(boost);

        int newMonths = remaining.compareTo(BigDecimal.ZERO) == 0
            ? 0
            : remaining.divide(newMonthly, 0, RoundingMode.CEILING).intValue();
        int sooner = Math.max(0, currentMonths - newMonths);

        String summary = boost.compareTo(BigDecimal.ZERO) > 0
            ? String.format("Boosting savings by %s %s/mo reaches '%s' %d month(s) sooner!",
                boost, goal.getCurrency(), goal.getName(), sooner)
            : "Increase category savings cut or extra contribution to simulate faster completion.";

        return new Phase5Dtos.WhatIfResponse(
            goal.getName(), remaining, boost, currentMonths, newMonths, sooner, summary
        );
    }

    private BigDecimal computeRecommendedEmergencyTarget(UUID userId) {
        LocalDate today = LocalDate.now();
        BigDecimal threeMoExp = transactionRepository.sumByUserAndTypeAndPeriod(
            userId, TransactionType.EXPENSE, today.minusMonths(3), today);
        return threeMoExp.divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(6))
            .setScale(2, RoundingMode.HALF_UP);
    }

    private GoalResponse toResponse(Goal goal) {
        BigDecimal remaining = goal.getTargetAmount().subtract(goal.getCurrentAmount()).max(BigDecimal.ZERO);
        double pct = goal.getTargetAmount().compareTo(BigDecimal.ZERO) > 0
            ? Math.min(100.0, Math.round(goal.getCurrentAmount()
                .multiply(BigDecimal.valueOf(100))
                .divide(goal.getTargetAmount(), 2, RoundingMode.HALF_UP)
                .doubleValue() * 10.0) / 10.0)
            : 0.0;

        LocalDate today = LocalDate.now();
        long monthsRemaining = Math.max(1, ChronoUnit.MONTHS.between(today.withDayOfMonth(1), goal.getTargetDate().withDayOfMonth(1)));
        BigDecimal monthlyRequired = remaining.divide(BigDecimal.valueOf(monthsRemaining), 2, RoundingMode.HALF_UP);

        LocalDate projectedDate = goal.getTargetDate();
        if (goal.getStatus() == GoalStatus.COMPLETED) {
            projectedDate = today;
        } else if (goal.getCurrentAmount().compareTo(BigDecimal.ZERO) > 0 && goal.getCreatedAt() != null) {
            LocalDate createdDate = goal.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            long elapsedDays = Math.max(1, ChronoUnit.DAYS.between(createdDate, today));
            BigDecimal ratePerDay = goal.getCurrentAmount().divide(BigDecimal.valueOf(elapsedDays), 4, RoundingMode.HALF_UP);
            if (ratePerDay.compareTo(BigDecimal.ZERO) > 0) {
                long daysNeeded = remaining.divide(ratePerDay, 0, RoundingMode.CEILING).longValue();
                projectedDate = today.plusDays(Math.min(daysNeeded, 3650L));
            }
        }

        BigDecimal recEmergency = goal.isEmergencyFund() ? computeRecommendedEmergencyTarget(goal.getUser().getId()) : null;

        return new GoalResponse(
            goal.getId(),
            goal.getName(),
            goal.getTargetAmount(),
            goal.getCurrentAmount(),
            remaining,
            pct,
            goal.getCurrency(),
            goal.getTargetDate(),
            projectedDate,
            monthlyRequired,
            goal.getCategoryLabel(),
            goal.getColor(),
            goal.getIcon(),
            goal.getStatus(),
            goal.getAutoAllocatePercent() != null ? goal.getAutoAllocatePercent() : BigDecimal.ZERO,
            goal.isEmergencyFund(),
            recEmergency
        );
    }
}
