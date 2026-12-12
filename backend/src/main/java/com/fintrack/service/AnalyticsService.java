package com.fintrack.service;

import com.fintrack.domain.entity.Budget;
import com.fintrack.domain.entity.Goal;
import com.fintrack.domain.entity.RecurringRule;
import com.fintrack.domain.entity.Transaction;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.GoalStatus;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.analytics.DashboardResponse;
import com.fintrack.dto.analytics.SafeToSpendResponse;
import com.fintrack.dto.analytics.SpendingAnalyticsResponse;
import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.dto.transaction.TransactionResponse;
import com.fintrack.mapper.TransactionMapper;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.BudgetRepository;
import com.fintrack.repository.GoalRepository;
import com.fintrack.repository.RecurringRuleRepository;
import com.fintrack.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;

/**
 * Computes dashboard summaries, multi-month trends, heatmaps, forecasts, and rule-based smart insights.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserService userService;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final BudgetRepository budgetRepository;
    private final RecurringRuleRepository recurringRuleRepository;
    private final GoalRepository goalRepository;
    private final BudgetService budgetService;
    private final CurrencyService currencyService;
    private final TransactionMapper transactionMapper;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(UUID userId, int month, int year) {
        User user = userService.getUserOrThrow(userId);
        String defaultCurrency = user.getDefaultCurrency();

        BigDecimal netBalance = accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId)
            .stream()
            .map(acc -> currencyService.convert(acc.getBalance(), acc.getCurrency(), defaultCurrency))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<Transaction> monthTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end);
        BigDecimal monthlyIncome = sumType(monthTxs, TransactionType.INCOME);
        BigDecimal monthlyExpense = sumType(monthTxs, TransactionType.EXPENSE);
        BigDecimal monthlySavings = monthlyIncome.subtract(monthlyExpense);

        double savingsRate = monthlyIncome.compareTo(BigDecimal.ZERO) > 0
            ? round1(monthlySavings.multiply(BigDecimal.valueOf(100))
                .divide(monthlyIncome, 2, RoundingMode.HALF_UP).doubleValue())
            : 0.0;

        List<DashboardResponse.CategorySpendItem> categoryBreakdown = computeCategoryBreakdown(monthTxs, monthlyExpense);

        // 6-month trend window ending at selected month
        YearMonth sixStartYm = ym.minusMonths(5);
        List<Transaction> sixMonthTxs = transactionRepository.findAllActiveInPeriodWithDetails(
            userId, sixStartYm.atDay(1), end
        );
        List<DashboardResponse.MonthlyTrendItem> monthlyTrend = buildMonthlyTrend(sixMonthTxs, sixStartYm, 6);

        List<BudgetResponse> budgetStatus = budgetService.listByPeriod(userId, month, year);

        var recentPage = transactionRepository.findAll(
            (root, q, cb) -> cb.and(
                cb.equal(root.get("user").get("id"), userId),
                cb.isFalse(root.get("deleted"))
            ),
            PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "transactionDate", "createdAt"))
        );
        List<TransactionResponse> recentTransactions = recentPage.getContent().stream()
            .map(transactionMapper::toResponse)
            .toList();

        YearMonth prevYm = ym.minusMonths(1);
        List<Transaction> prevMonthTxs = transactionRepository.findAllActiveInPeriodWithDetails(
            userId, prevYm.atDay(1), prevYm.atEndOfMonth()
        );
        List<DashboardResponse.SmartInsight> insights = generateSmartInsights(
            userId, ym, monthTxs, prevMonthTxs, sixMonthTxs, defaultCurrency
        );

        return new DashboardResponse(
            defaultCurrency,
            netBalance,
            monthlyIncome,
            monthlyExpense,
            monthlySavings,
            savingsRate,
            categoryBreakdown,
            monthlyTrend,
            budgetStatus,
            recentTransactions,
            insights
        );
    }

    @Transactional(readOnly = true)
    public SpendingAnalyticsResponse getSpendingAnalytics(UUID userId, int month, int year) {
        User user = userService.getUserOrThrow(userId);
        String currency = user.getDefaultCurrency();
        YearMonth ym = YearMonth.of(year, month);
        YearMonth prevYm = ym.minusMonths(1);

        List<Transaction> currentTxs = transactionRepository.findAllActiveInPeriodWithDetails(
            userId, ym.atDay(1), ym.atEndOfMonth()
        );
        List<Transaction> previousTxs = transactionRepository.findAllActiveInPeriodWithDetails(
            userId, prevYm.atDay(1), prevYm.atEndOfMonth()
        );
        List<Transaction> sixMonthTxs = transactionRepository.findAllActiveInPeriodWithDetails(
            userId, ym.minusMonths(5).atDay(1), ym.atEndOfMonth()
        );

        BigDecimal currIncome = sumType(currentTxs, TransactionType.INCOME);
        BigDecimal prevIncome = sumType(previousTxs, TransactionType.INCOME);
        BigDecimal currExpense = sumType(currentTxs, TransactionType.EXPENSE);
        BigDecimal prevExpense = sumType(previousTxs, TransactionType.EXPENSE);

        var monthOverMonth = new SpendingAnalyticsResponse.MonthComparison(
            currIncome, prevIncome, pctChange(currIncome, prevIncome),
            currExpense, prevExpense, pctChange(currExpense, prevExpense)
        );

        List<SpendingAnalyticsResponse.CategoryComparison> categoryComparisons =
            buildCategoryComparisons(currentTxs, previousTxs);

        List<SpendingAnalyticsResponse.DailySpendPoint> dailyHeatmap = buildDailyHeatmap(currentTxs, ym);
        List<SpendingAnalyticsResponse.WeekdaySpendPoint> weekdayBreakdown = buildWeekdayBreakdown(currentTxs);
        List<SpendingAnalyticsResponse.CategoryTrendSeries> categoryTrends = buildCategoryTrends(sixMonthTxs, ym.minusMonths(5));
        SpendingAnalyticsResponse.SpendForecast forecast = buildForecast(userId, ym, currExpense);
        List<DashboardResponse.SmartInsight> insights = generateSmartInsights(
            userId, ym, currentTxs, previousTxs, sixMonthTxs, currency
        );

        return new SpendingAnalyticsResponse(
            currency,
            month,
            year,
            monthOverMonth,
            categoryComparisons,
            dailyHeatmap,
            weekdayBreakdown,
            categoryTrends,
            forecast,
            insights
        );
    }

    /**
     * Safe-to-Spend = (monthlyIncome - fixedBillsRemaining - savingsAllocation - spentBeforeToday) / daysLeftInMonth.
     */
    @Transactional(readOnly = true)
    public SafeToSpendResponse getSafeToSpend(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        String currency = user.getDefaultCurrency();
        LocalDate today = LocalDate.now();
        YearMonth ym = YearMonth.from(today);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        List<Transaction> monthTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, monthStart, monthEnd);
        BigDecimal monthlyIncome = sumType(monthTxs, TransactionType.INCOME);
        if (monthlyIncome.compareTo(BigDecimal.ZERO) == 0 && user.getMonthlyBudgetLimit() != null) {
            monthlyIncome = user.getMonthlyBudgetLimit();
        }

        BigDecimal spentToday = monthTxs.stream()
            .filter(t -> t.getType() == TransactionType.EXPENSE && t.getTransactionDate().equals(today))
            .map(Transaction::getConvertedAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal spentThisMonth = sumType(monthTxs, TransactionType.EXPENSE);
        BigDecimal spentBeforeToday = spentThisMonth.subtract(spentToday);

        BigDecimal fixedBillsRemaining = recurringRuleRepository
            .findByUserIdAndActiveTrueAndNextDueDateBetweenOrderByNextDueDateAsc(userId, today, monthEnd)
            .stream()
            .filter(r -> r.getType() == TransactionType.EXPENSE)
            .map(r -> currencyService.convert(r.getAmount(), r.getCurrency(), currency))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal savingsAllocation = BigDecimal.ZERO;
        for (Goal g : goalRepository.findByUserIdOrderByTargetDateAsc(userId)) {
            if (g.getStatus() == GoalStatus.ACTIVE && g.getAutoAllocatePercent() != null
                && g.getAutoAllocatePercent().compareTo(BigDecimal.ZERO) > 0) {
                savingsAllocation = savingsAllocation.add(
                    monthlyIncome.multiply(g.getAutoAllocatePercent())
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                );
            }
        }

        int daysLeft = Math.max(1, ym.lengthOfMonth() - today.getDayOfMonth() + 1);
        BigDecimal pool = monthlyIncome.subtract(fixedBillsRemaining).subtract(savingsAllocation).subtract(spentBeforeToday);
        BigDecimal dailyAllowance = pool.compareTo(BigDecimal.ZERO) > 0
            ? pool.divide(BigDecimal.valueOf(daysLeft), 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        BigDecimal dailyRemaining = dailyAllowance.subtract(spentToday);
        double ratio = dailyAllowance.compareTo(BigDecimal.ZERO) > 0
            ? round1(spentToday.multiply(BigDecimal.valueOf(100)).divide(dailyAllowance, 2, RoundingMode.HALF_UP).doubleValue())
            : (spentToday.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0);

        String status = ratio >= 100.0 ? "EXCEEDED" : (ratio >= 80.0 ? "WARNING" : "ON_TRACK");

        return new SafeToSpendResponse(
            currency,
            monthlyIncome,
            fixedBillsRemaining,
            savingsAllocation,
            spentThisMonth,
            spentToday,
            daysLeft,
            dailyAllowance,
            dailyRemaining,
            ratio,
            status
        );
    }

    private List<DashboardResponse.CategorySpendItem> computeCategoryBreakdown(
        List<Transaction> txs,
        BigDecimal totalExpense
    ) {
        Map<UUID, List<Transaction>> grouped = new LinkedHashMap<>();
        for (Transaction tx : txs) {
            if (tx.getType() == TransactionType.EXPENSE && tx.getCategory() != null) {
                grouped.computeIfAbsent(tx.getCategory().getId(), k -> new ArrayList<>()).add(tx);
            }
        }

        return grouped.entrySet().stream()
            .map(entry -> {
                Transaction sample = entry.getValue().get(0);
                BigDecimal sum = entry.getValue().stream()
                    .map(Transaction::getConvertedAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
                double pct = totalExpense.compareTo(BigDecimal.ZERO) > 0
                    ? round1(sum.multiply(BigDecimal.valueOf(100))
                        .divide(totalExpense, 2, RoundingMode.HALF_UP).doubleValue())
                    : 0.0;
                return new DashboardResponse.CategorySpendItem(
                    sample.getCategory().getId(),
                    sample.getCategory().getName(),
                    sample.getCategory().getColor(),
                    sample.getCategory().getIcon(),
                    sum,
                    pct
                );
            })
            .sorted(Comparator.comparing(DashboardResponse.CategorySpendItem::amount).reversed())
            .toList();
    }

    private List<DashboardResponse.MonthlyTrendItem> buildMonthlyTrend(
        List<Transaction> txs,
        YearMonth startYm,
        int months
    ) {
        Map<YearMonth, BigDecimal> incomeMap = new HashMap<>();
        Map<YearMonth, BigDecimal> expenseMap = new HashMap<>();

        for (Transaction tx : txs) {
            YearMonth txYm = YearMonth.from(tx.getTransactionDate());
            if (tx.getType() == TransactionType.INCOME) {
                incomeMap.merge(txYm, tx.getConvertedAmount(), BigDecimal::add);
            } else if (tx.getType() == TransactionType.EXPENSE) {
                expenseMap.merge(txYm, tx.getConvertedAmount(), BigDecimal::add);
            }
        }

        List<DashboardResponse.MonthlyTrendItem> list = new ArrayList<>();
        for (int i = 0; i < months; i++) {
            YearMonth cursor = startYm.plusMonths(i);
            BigDecimal inc = incomeMap.getOrDefault(cursor, BigDecimal.ZERO);
            BigDecimal exp = expenseMap.getOrDefault(cursor, BigDecimal.ZERO);
            String label = cursor.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                + " '" + String.format("%02d", cursor.getYear() % 100);
            list.add(new DashboardResponse.MonthlyTrendItem(
                label, cursor.getYear(), cursor.getMonthValue(), inc, exp, inc.subtract(exp)
            ));
        }
        return list;
    }

    private List<SpendingAnalyticsResponse.CategoryComparison> buildCategoryComparisons(
        List<Transaction> currentTxs,
        List<Transaction> previousTxs
    ) {
        Map<String, BigDecimal> currMap = new HashMap<>();
        Map<String, String> colorMap = new HashMap<>();
        for (Transaction tx : currentTxs) {
            if (tx.getType() == TransactionType.EXPENSE && tx.getCategory() != null) {
                String name = tx.getCategory().getName();
                currMap.merge(name, tx.getConvertedAmount(), BigDecimal::add);
                colorMap.putIfAbsent(name, tx.getCategory().getColor());
            }
        }
        Map<String, BigDecimal> prevMap = new HashMap<>();
        for (Transaction tx : previousTxs) {
            if (tx.getType() == TransactionType.EXPENSE && tx.getCategory() != null) {
                String name = tx.getCategory().getName();
                prevMap.merge(name, tx.getConvertedAmount(), BigDecimal::add);
                colorMap.putIfAbsent(name, tx.getCategory().getColor());
            }
        }

        Set<String> allCategories = new LinkedHashSet<>();
        allCategories.addAll(currMap.keySet());
        allCategories.addAll(prevMap.keySet());

        return allCategories.stream()
            .map(name -> {
                BigDecimal curr = currMap.getOrDefault(name, BigDecimal.ZERO);
                BigDecimal prev = prevMap.getOrDefault(name, BigDecimal.ZERO);
                return new SpendingAnalyticsResponse.CategoryComparison(
                    name, colorMap.getOrDefault(name, "#6366F1"), curr, prev, pctChange(curr, prev)
                );
            })
            .sorted(Comparator.comparing(SpendingAnalyticsResponse.CategoryComparison::currentAmount).reversed())
            .toList();
    }

    private List<SpendingAnalyticsResponse.DailySpendPoint> buildDailyHeatmap(List<Transaction> txs, YearMonth ym) {
        Map<LocalDate, BigDecimal> amountByDay = new HashMap<>();
        Map<LocalDate, Integer> countByDay = new HashMap<>();

        for (Transaction tx : txs) {
            if (tx.getType() == TransactionType.EXPENSE) {
                amountByDay.merge(tx.getTransactionDate(), tx.getConvertedAmount(), BigDecimal::add);
                countByDay.merge(tx.getTransactionDate(), 1, Integer::sum);
            }
        }

        List<SpendingAnalyticsResponse.DailySpendPoint> points = new ArrayList<>();
        for (int day = 1; day <= ym.lengthOfMonth(); day++) {
            LocalDate d = ym.atDay(day);
            points.add(new SpendingAnalyticsResponse.DailySpendPoint(
                d,
                amountByDay.getOrDefault(d, BigDecimal.ZERO),
                countByDay.getOrDefault(d, 0)
            ));
        }
        return points;
    }

    private List<SpendingAnalyticsResponse.WeekdaySpendPoint> buildWeekdayBreakdown(List<Transaction> txs) {
        Map<DayOfWeek, BigDecimal> byDow = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek dow : DayOfWeek.values()) {
            byDow.put(dow, BigDecimal.ZERO);
        }
        for (Transaction tx : txs) {
            if (tx.getType() == TransactionType.EXPENSE) {
                byDow.merge(tx.getTransactionDate().getDayOfWeek(), tx.getConvertedAmount(), BigDecimal::add);
            }
        }
        return Arrays.stream(DayOfWeek.values())
            .map(dow -> new SpendingAnalyticsResponse.WeekdaySpendPoint(
                dow.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                byDow.get(dow)
            ))
            .toList();
    }

    private List<SpendingAnalyticsResponse.CategoryTrendSeries> buildCategoryTrends(
        List<Transaction> sixMonthTxs,
        YearMonth startYm
    ) {
        Map<String, BigDecimal> totals = new HashMap<>();
        Map<String, String> colors = new HashMap<>();
        Map<String, Map<YearMonth, BigDecimal>> byCatMonth = new HashMap<>();

        for (Transaction tx : sixMonthTxs) {
            if (tx.getType() == TransactionType.EXPENSE && tx.getCategory() != null) {
                String cat = tx.getCategory().getName();
                totals.merge(cat, tx.getConvertedAmount(), BigDecimal::add);
                colors.putIfAbsent(cat, tx.getCategory().getColor());
                byCatMonth.computeIfAbsent(cat, k -> new HashMap<>())
                    .merge(YearMonth.from(tx.getTransactionDate()), tx.getConvertedAmount(), BigDecimal::add);
            }
        }

        return totals.entrySet().stream()
            .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
            .limit(5)
            .map(entry -> {
                String cat = entry.getKey();
                Map<YearMonth, BigDecimal> mMap = byCatMonth.getOrDefault(cat, Map.of());
                List<SpendingAnalyticsResponse.MonthlyValue> pts = new ArrayList<>();
                for (int i = 0; i < 6; i++) {
                    YearMonth cursor = startYm.plusMonths(i);
                    String label = cursor.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
                    pts.add(new SpendingAnalyticsResponse.MonthlyValue(label, mMap.getOrDefault(cursor, BigDecimal.ZERO)));
                }
                return new SpendingAnalyticsResponse.CategoryTrendSeries(cat, colors.get(cat), pts);
            })
            .toList();
    }

    private SpendingAnalyticsResponse.SpendForecast buildForecast(UUID userId, YearMonth ym, BigDecimal currentSpend) {
        LocalDate today = LocalDate.now();
        int daysInMonth = ym.lengthOfMonth();
        int daysElapsed;
        if (ym.equals(YearMonth.from(today))) {
            daysElapsed = Math.max(1, today.getDayOfMonth());
        } else if (ym.isBefore(YearMonth.from(today))) {
            daysElapsed = daysInMonth;
        } else {
            daysElapsed = 1;
        }

        BigDecimal dailyAvg = currentSpend.divide(BigDecimal.valueOf(daysElapsed), 2, RoundingMode.HALF_UP);
        BigDecimal projected = dailyAvg.multiply(BigDecimal.valueOf(daysInMonth)).setScale(2, RoundingMode.HALF_UP);

        BigDecimal overallLimit = budgetRepository
            .findByUserIdAndCategoryIsNullAndMonthAndYear(userId, ym.getMonthValue(), ym.getYear())
            .map(Budget::getAmountLimit)
            .orElse(null);
        BigDecimal variance = overallLimit != null ? overallLimit.subtract(projected) : null;

        return new SpendingAnalyticsResponse.SpendForecast(
            currentSpend, daysElapsed, daysInMonth, dailyAvg, projected, overallLimit, variance
        );
    }

    private List<DashboardResponse.SmartInsight> generateSmartInsights(
        UUID userId,
        YearMonth ym,
        List<Transaction> currTxs,
        List<Transaction> prevTxs,
        List<Transaction> sixMonthTxs,
        String currency
    ) {
        List<DashboardResponse.SmartInsight> insights = new ArrayList<>();

        // 1. Category MoM spike / drop insights
        List<SpendingAnalyticsResponse.CategoryComparison> comparisons = buildCategoryComparisons(currTxs, prevTxs);
        for (var cmp : comparisons) {
            if (cmp.previousAmount().compareTo(BigDecimal.ZERO) > 0 && cmp.changePercent() >= 25.0) {
                insights.add(new DashboardResponse.SmartInsight(
                    "spike-" + cmp.categoryName().toLowerCase().replace(" ", "-"),
                    "warning",
                    cmp.categoryName() + " spend is up " + Math.round(cmp.changePercent()) + "%",
                    String.format("You spent %s %s on %s compared to %s %s last month.",
                        cmp.currentAmount(), currency, cmp.categoryName(), cmp.previousAmount(), currency),
                    "+" + Math.round(cmp.changePercent()) + "%"
                ));
                if (insights.size() >= 2) break;
            }
        }

        // 2. Positive savings / spend drop insight
        comparisons.stream()
            .filter(cmp -> cmp.previousAmount().compareTo(BigDecimal.valueOf(20)) > 0 && cmp.changePercent() <= -15.0)
            .findFirst()
            .ifPresent(cmp -> insights.add(new DashboardResponse.SmartInsight(
                "drop-" + cmp.categoryName().toLowerCase().replace(" ", "-"),
                "positive",
                "Saved on " + cmp.categoryName(),
                String.format("Your %s spending dropped %.0f%% compared to last month.",
                    cmp.categoryName(), Math.abs(cmp.changePercent())),
                Math.round(cmp.changePercent()) + "%"
            )));

        // 3. Unusual single-transaction detection (> 2.5x 6-month average expense)
        List<BigDecimal> histExpenses = sixMonthTxs.stream()
            .filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount)
            .toList();
        if (histExpenses.size() >= 5) {
            BigDecimal avg = histExpenses.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(histExpenses.size()), 2, RoundingMode.HALF_UP);
            BigDecimal threshold = avg.multiply(new BigDecimal("2.5"));
            currTxs.stream()
                .filter(t -> t.getType() == TransactionType.EXPENSE && t.getConvertedAmount().compareTo(threshold) > 0)
                .max(Comparator.comparing(Transaction::getConvertedAmount))
                .ifPresent(outlier -> insights.add(new DashboardResponse.SmartInsight(
                    "unusual-" + outlier.getId(),
                    "warning",
                    "Unusual spend detected",
                    String.format("%s (%s %s) is significantly higher than your typical %s %s transaction.",
                        outlier.getMerchant() != null ? outlier.getMerchant() : "Transaction",
                        outlier.getConvertedAmount(), currency, avg, currency),
                    outlier.getConvertedAmount() + " " + currency
                )));
        }

        // 4. Month-end forecast vs overall budget
        BigDecimal currExpense = sumType(currTxs, TransactionType.EXPENSE);
        SpendingAnalyticsResponse.SpendForecast forecast = buildForecast(userId, ym, currExpense);
        if (forecast.projectedVariance() != null && forecast.projectedVariance().compareTo(BigDecimal.ZERO) < 0) {
            insights.add(new DashboardResponse.SmartInsight(
                "forecast-overrun",
                "danger",
                "Projected to exceed monthly budget",
                String.format("At %s %s/day, month-end spend could reach %s %s (over your %s %s budget).",
                    forecast.dailyAverage(), currency, forecast.projectedMonthEndSpend(), currency,
                    forecast.overallBudgetLimit(), currency),
                forecast.projectedMonthEndSpend() + " " + currency
            ));
        }

        if (insights.isEmpty()) {
            BigDecimal currIncome = sumType(currTxs, TransactionType.INCOME);
            if (currIncome.compareTo(currExpense) > 0) {
                insights.add(new DashboardResponse.SmartInsight(
                    "healthy-cashflow",
                    "positive",
                    "Healthy cashflow this month",
                    "Your income is outpacing your expenses. Keep channeling surplus into your savings goals.",
                    "On Track"
                ));
            }
        }
        return insights;
    }

    private BigDecimal sumType(List<Transaction> txs, TransactionType type) {
        return txs.stream()
            .filter(t -> t.getType() == type)
            .map(Transaction::getConvertedAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private double pctChange(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) == 0) {
            return current != null && current.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0;
        }
        return round1(current.subtract(previous)
            .multiply(BigDecimal.valueOf(100))
            .divide(previous, 2, RoundingMode.HALF_UP)
            .doubleValue());
    }

    private double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
