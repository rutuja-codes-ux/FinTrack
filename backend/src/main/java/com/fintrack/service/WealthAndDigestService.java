package com.fintrack.service;

import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;

/**
 * Computes Net Worth & Assets, Financial Health Score (0-100), and Weekly/Monthly Digests.
 */
@Service
@RequiredArgsConstructor
public class WealthAndDigestService {

    private final AssetRepository assetRepository;
    private final NetWorthSnapshotRepository snapshotRepository;
    private final AccountRepository accountRepository;
    private final CreditCardRepository cardRepository;
    private final LoanRepository loanRepository;
    private final TransactionRepository transactionRepository;
    private final GoalRepository goalRepository;
    private final BudgetService budgetService;
    private final BillAndSubscriptionService billService;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final NotificationService notificationService;
    private final MailNotificationService mailNotificationService;
    private final UserRepository userRepository;

    @Transactional
    public Phase5Dtos.NetWorthSummaryResponse getNetWorth(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        String curr = user.getDefaultCurrency();

        BigDecimal accountsTotal = accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId)
            .stream()
            .map(a -> currencyService.convert(a.getBalance(), a.getCurrency(), curr))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Phase5Dtos.AssetResponse> assetResponses = assetRepository.findByUserIdOrderByCreatedAtAsc(userId)
            .stream()
            .map(a -> new Phase5Dtos.AssetResponse(
                a.getId(), a.getName(), a.getAssetType(), a.getCurrentValue(),
                currencyService.convert(a.getCurrentValue(), a.getCurrency(), curr),
                a.getCurrency(), a.getNotes()))
            .toList();

        BigDecimal assetsTotal = assetResponses.stream()
            .map(Phase5Dtos.AssetResponse::convertedValue)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal cardsDebt = cardRepository.findByUserIdOrderByCreatedAtAsc(userId)
            .stream()
            .map(c -> currencyService.convert(c.getCurrentBalance(), c.getCurrency(), curr))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal loansDebt = loanRepository.findByUserIdOrderByNextDueDateAsc(userId)
            .stream()
            .map(l -> currencyService.convert(l.getRemainingPrincipal(), l.getCurrency(), curr))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalAssets = accountsTotal.add(assetsTotal);
        BigDecimal totalLiabilities = cardsDebt.add(loansDebt);
        BigDecimal netWorth = totalAssets.subtract(totalLiabilities);

        // Persist current month's snapshot
        LocalDate today = LocalDate.now();
        NetWorthSnapshot snap = snapshotRepository
            .findByUserIdAndMonthAndYear(userId, today.getMonthValue(), today.getYear())
            .orElseGet(() -> NetWorthSnapshot.builder()
                .user(user).month(today.getMonthValue()).year(today.getYear()).build());
        snap.setTotalAssets(totalAssets);
        snap.setTotalLiabilities(totalLiabilities);
        snap.setNetWorth(netWorth);
        snapshotRepository.save(snap);

        List<Phase5Dtos.NetWorthPoint> timeline = snapshotRepository.findByUserIdOrderByYearAscMonthAsc(userId)
            .stream()
            .map(s -> {
                String label = YearMonth.of(s.getYear(), s.getMonth()).getMonth()
                    .getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " '" + String.format("%02d", s.getYear() % 100);
                return new Phase5Dtos.NetWorthPoint(
                    label, s.getMonth(), s.getYear(), s.getTotalAssets(), s.getTotalLiabilities(), s.getNetWorth());
            })
            .toList();

        return new Phase5Dtos.NetWorthSummaryResponse(
            curr, accountsTotal, assetsTotal, totalAssets, cardsDebt, loansDebt, totalLiabilities,
            netWorth, assetResponses, timeline
        );
    }

    @Transactional
    public Phase5Dtos.AssetResponse addAsset(UUID userId, Phase5Dtos.AssetRequest req) {
        User user = userService.getUserOrThrow(userId);
        String curr = req.currency() != null ? req.currency().toUpperCase() : user.getDefaultCurrency();
        Asset saved = assetRepository.save(Asset.builder()
            .user(user)
            .name(req.name().trim())
            .assetType(req.assetType().trim().toUpperCase())
            .currentValue(req.currentValue())
            .currency(curr)
            .notes(req.notes())
            .build());
        return new Phase5Dtos.AssetResponse(
            saved.getId(), saved.getName(), saved.getAssetType(), saved.getCurrentValue(),
            currencyService.convert(saved.getCurrentValue(), curr, user.getDefaultCurrency()),
            saved.getCurrency(), saved.getNotes()
        );
    }

    @Transactional
    public void deleteAsset(UUID userId, UUID id) {
        Asset asset = assetRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Asset not found"));
        assetRepository.delete(asset);
    }

    /**
     * Financial Health Score (0-100): Savings rate + Emergency fund + Debt-to-income + Budget adherence + Bill punctuality.
     */
    @Transactional(readOnly = true)
    public Phase5Dtos.HealthScoreResponse getHealthScore(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        String curr = user.getDefaultCurrency();
        LocalDate today = LocalDate.now();
        YearMonth ym = YearMonth.from(today);

        List<Transaction> monthTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, ym.atDay(1), ym.atEndOfMonth());
        BigDecimal income = monthTxs.stream().filter(t -> t.getType() == TransactionType.INCOME)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expense = monthTxs.stream().filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        // 1. Savings Rate (0-20)
        double savingsRate = income.compareTo(BigDecimal.ZERO) > 0
            ? income.subtract(expense).multiply(BigDecimal.valueOf(100)).divide(income, 2, RoundingMode.HALF_UP).doubleValue()
            : 0.0;
        int savingsScore = savingsRate >= 30 ? 20 : (savingsRate >= 20 ? 16 : (savingsRate >= 10 ? 12 : (savingsRate > 0 ? 6 : 2)));

        // 2. Emergency Fund (0-20) -> 6x monthly expense
        List<Transaction> threeMonthTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, today.minusMonths(3), today);
        BigDecimal threeMonthExp = threeMonthTxs.stream().filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal avgMonthlyExp = threeMonthExp.divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP);
        if (avgMonthlyExp.compareTo(BigDecimal.ZERO) == 0) avgMonthlyExp = expense;

        BigDecimal liquidCash = accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId)
            .stream().map(a -> currencyService.convert(a.getBalance(), a.getCurrency(), curr))
            .reduce(BigDecimal.ZERO, BigDecimal::add).max(BigDecimal.ZERO);
        BigDecimal emergencyGoalAmt = goalRepository.findByUserIdOrderByTargetDateAsc(userId).stream()
            .filter(Goal::isEmergencyFund)
            .map(g -> currencyService.convert(g.getCurrentAmount(), g.getCurrency(), curr))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalEmergencyBuffer = liquidCash.add(emergencyGoalAmt);

        double monthsCovered = avgMonthlyExp.compareTo(BigDecimal.ZERO) > 0
            ? totalEmergencyBuffer.divide(avgMonthlyExp, 2, RoundingMode.HALF_UP).doubleValue()
            : (totalEmergencyBuffer.compareTo(BigDecimal.ZERO) > 0 ? 6.0 : 0.0);
        int emergencyScore = monthsCovered >= 6 ? 20 : (monthsCovered >= 3 ? 15 : (monthsCovered >= 1 ? 9 : 3));
        BigDecimal recommendedEmergency = avgMonthlyExp.multiply(BigDecimal.valueOf(6)).setScale(2, RoundingMode.HALF_UP);

        // 3. Debt-to-Income & Utilization (0-20)
        List<Phase4Dtos.CreditCardResponse> cards = cardRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
            .map(c -> {
                double util = c.getCreditLimit().compareTo(BigDecimal.ZERO) > 0
                    ? c.getCurrentBalance().multiply(BigDecimal.valueOf(100)).divide(c.getCreditLimit(), 2, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
                return new Phase4Dtos.CreditCardResponse(c.getId(), c.getName(), c.getLastFour(), c.getCreditLimit(),
                    c.getCurrentBalance(), c.getStatementBalance(), c.getMinimumDue(), util, c.getBillingCycleDay(),
                    c.getDueDay(), today, 0, false, c.getCurrency(), c.getColor());
            }).toList();
        double maxUtil = cards.stream().mapToDouble(Phase4Dtos.CreditCardResponse::utilizationPercent).max().orElse(0.0);
        BigDecimal monthlyEmi = loanRepository.findByUserIdOrderByNextDueDateAsc(userId).stream()
            .map(l -> currencyService.convert(l.getEmiAmount(), l.getCurrency(), curr))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        double dti = income.compareTo(BigDecimal.ZERO) > 0
            ? monthlyEmi.multiply(BigDecimal.valueOf(100)).divide(income, 2, RoundingMode.HALF_UP).doubleValue()
            : 0.0;
        int debtScore = (maxUtil <= 30 && dti <= 30) ? 20 : (maxUtil <= 60 && dti <= 45 ? 13 : 6);

        // 4. Budget Adherence (0-20)
        List<BudgetResponse> budgets = budgetService.listByPeriod(userId, today.getMonthValue(), today.getYear());
        long exceededCount = budgets.stream().filter(b -> "EXCEEDED".equals(b.status())).count();
        long warningCount = budgets.stream().filter(b -> "WARNING".equals(b.status())).count();
        int budgetScore = budgets.isEmpty() ? 14 : (exceededCount == 0 && warningCount == 0 ? 20 : (exceededCount == 0 ? 14 : 7));

        // 5. Bill Punctuality (0-20)
        List<Phase4Dtos.BillResponse> bills = billService.listBills(userId);
        long overdueBills = bills.stream().filter(b -> "OVERDUE".equals(b.dueStatus())).count();
        int billScore = overdueBills == 0 ? 20 : (overdueBills == 1 ? 12 : 5);

        int total = savingsScore + emergencyScore + debtScore + budgetScore + billScore;
        String grade = total >= 85 ? "Excellent" : (total >= 70 ? "Strong" : (total >= 50 ? "Fair" : "Needs Focus"));

        List<Phase5Dtos.HealthFactor> factors = List.of(
            new Phase5Dtos.HealthFactor("Savings Rate", savingsScore, 20,
                savingsScore >= 16 ? "GOOD" : "IMPROVE",
                String.format("Current savings rate is %.1f%%. Aim for 20-30%% monthly.", savingsRate)),
            new Phase5Dtos.HealthFactor("Emergency Fund", emergencyScore, 20,
                emergencyScore >= 15 ? "GOOD" : "IMPROVE",
                String.format("Covers %.1f months of expenses (target: 6 months).", monthsCovered)),
            new Phase5Dtos.HealthFactor("Debt & Credit Utilization", debtScore, 20,
                debtScore >= 15 ? "GOOD" : "IMPROVE",
                String.format("Max card utilization %.1f%%, EMI DTI %.1f%% (keep under 30%%).", maxUtil, dti)),
            new Phase5Dtos.HealthFactor("Budget Adherence", budgetScore, 20,
                budgetScore >= 15 ? "GOOD" : "IMPROVE",
                exceededCount > 0 ? exceededCount + " budget(s) exceeded this month." : "All budgets are on track."),
            new Phase5Dtos.HealthFactor("Bill Punctuality", billScore, 20,
                billScore == 20 ? "GOOD" : "IMPROVE",
                overdueBills > 0 ? overdueBills + " overdue bill(s) require attention." : "Zero overdue bills.")
        );

        return new Phase5Dtos.HealthScoreResponse(
            total, grade, Math.round(monthsCovered * 10.0) / 10.0, recommendedEmergency, factors
        );
    }

    @Transactional(readOnly = true)
    public Phase5Dtos.DigestResponse buildDigest(UUID userId, String period) {
        User user = userService.getUserOrThrow(userId);
        String curr = user.getDefaultCurrency();
        LocalDate today = LocalDate.now();
        boolean isWeekly = "weekly".equalsIgnoreCase(period);

        LocalDate start = isWeekly ? today.minusDays(7) : today.withDayOfMonth(1);
        LocalDate prevStart = isWeekly ? start.minusDays(7) : start.minusMonths(1);
        LocalDate prevEnd = start.minusDays(1);

        List<Transaction> currTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, today);
        List<Transaction> prevTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, prevStart, prevEnd);

        BigDecimal income = currTxs.stream().filter(t -> t.getType() == TransactionType.INCOME)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expense = currTxs.stream().filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal prevExpense = prevTxs.stream().filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal netSaved = income.subtract(expense);

        List<String> wins = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (prevExpense.compareTo(BigDecimal.ZERO) > 0 && expense.compareTo(prevExpense) < 0) {
            double pct = prevExpense.subtract(expense).multiply(BigDecimal.valueOf(100))
                .divide(prevExpense, 1, RoundingMode.HALF_UP).doubleValue();
            wins.add(String.format("Spent %.0f%% less than the previous %s.", pct, isWeekly ? "week" : "month"));
        }
        if (netSaved.compareTo(BigDecimal.ZERO) > 0) {
            wins.add(String.format("Positive net cashflow: saved %s %s.", netSaved, curr));
        }

        for (BudgetResponse b : budgetService.listByPeriod(userId, today.getMonthValue(), today.getYear())) {
            if ("EXCEEDED".equals(b.status())) {
                warnings.add(b.categoryName() + " budget exceeded (" + b.utilizationPercent() + "%).");
            } else if ("WARNING".equals(b.status())) {
                warnings.add(b.categoryName() + " budget is at " + b.utilizationPercent() + "%.");
            }
        }

        List<Phase4Dtos.BillResponse> upcoming = billService.listBills(userId).stream()
            .filter(b -> b.daysUntilDue() >= 0 && b.daysUntilDue() <= 7)
            .toList();

        return new Phase5Dtos.DigestResponse(
            isWeekly ? "weekly" : "monthly",
            curr, income, expense, netSaved, wins, warnings, upcoming
        );
    }

    @Transactional
    public Phase5Dtos.DigestResponse deliverDigest(UUID userId, String period) {
        userService.requireNonGuest(userId, "deliver email digests");
        User user = userService.getUserOrThrow(userId);
        Phase5Dtos.DigestResponse digest = buildDigest(userId, period);
        String title = (digest.period().equals("weekly") ? "Weekly" : "Monthly") + " Financial Digest";
        String body = String.format(
            "Income: %s %s | Expense: %s %s | Net Saved: %s %s | Upcoming Bills: %d",
            digest.totalIncome(), digest.currency(), digest.totalExpense(), digest.currency(),
            digest.netSaved(), digest.currency(), digest.upcomingBills().size()
        );
        notificationService.notify(user, NotificationType.SYSTEM, title, body, null);
        mailNotificationService.sendEmail(user.getEmail(), "FinTrack " + title, body);
        return digest;
    }

    @Scheduled(cron = "0 0 8 * * MON")
    @Transactional
    public void scheduledWeeklyDigest() {
        for (User u : userRepository.findAll()) {
            if (!u.isGuest() && u.getEmail() != null) {
                deliverDigest(u.getId(), "weekly");
            }
        }
    }
}
