package com.fintrack.service;

import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.dto.report.ReportDtos;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.event.TransactionChangedEvent;
import com.fintrack.exception.BadRequestException;
import com.fintrack.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Generates structured financial report JSON models across all 11 report types and custom builder filters.
 * Frontend views, PDF exports, Excel exports, and CSV exports all consume this identical ReportResponse model.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final RecurringRuleRepository recurringRuleRepository;
    private final BudgetService budgetService;
    private final AnalyticsService analyticsService;
    private final BillAndSubscriptionService billService;
    private final CardAndLoanService cardAndLoanService;
    private final WealthAndDigestService wealthService;
    private final TaxService taxService;
    private final SplitService splitService;
    private final UserService userService;
    private final CurrencyService currencyService;

    private final Map<String, ReportDtos.ReportResponse> reportCache = new ConcurrentHashMap<>();

    @EventListener
    public void evictCacheOnTransactionChange(TransactionChangedEvent event) {
        String prefix = event.userId().toString() + "|";
        reportCache.keySet().removeIf(k -> k.startsWith(prefix));
    }

    @Transactional
    public ReportDtos.ReportResponse generateReport(UUID userId, ReportDtos.ReportFilterRequest req) {
        String type = normalizeType(req.reportType());
        LocalDate end = req.endDate() != null ? req.endDate() : LocalDate.now();
        LocalDate start = req.startDate() != null ? req.startDate() : end.withDayOfMonth(1);
        if (start.isAfter(end)) {
            throw new BadRequestException("Start date cannot be after end date");
        }

        String cacheKey = buildCacheKey(userId, type, start, end, req);
        if (!"CUSTOM".equals(type) && reportCache.containsKey(cacheKey)) {
            return reportCache.get(cacheKey);
        }

        User user = userService.getUserOrThrow(userId);
        ReportDtos.ReportResponse response = switch (type) {
            case "MONTHLY_STATEMENT" -> buildMonthlyStatement(user, start, end, req);
            case "ANNUAL_SUMMARY" -> buildAnnualSummary(user, end.getYear());
            case "CATEGORY_DEEP_DIVE" -> buildCategoryDeepDive(user, start, end, req.categoryId());
            case "CASH_FLOW" -> buildCashFlowReport(user, start, end);
            case "BUDGET_PERFORMANCE" -> buildBudgetPerformance(user, end.getMonthValue(), end.getYear());
            case "NET_WORTH" -> buildNetWorthReport(user);
            case "DEBT_CREDIT" -> buildDebtAndCreditReport(user);
            case "SUBSCRIPTIONS_BILLS" -> buildSubscriptionsAndBillsReport(user);
            case "TAX_INDIA" -> buildTaxIndiaReport(user, end.getYear());
            case "SHARED_EXPENSES" -> buildSharedExpensesReport(user);
            case "CUSTOM" -> buildCustomReport(user, start, end, req);
            default -> throw new BadRequestException("Unsupported report type: " + req.reportType());
        };

        if (!"CUSTOM".equals(type)) {
            reportCache.put(cacheKey, response);
        }
        return response;
    }

    private ReportDtos.ReportResponse buildMonthlyStatement(
        User user,
        LocalDate start,
        LocalDate end,
        ReportDtos.ReportFilterRequest req
    ) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        List<Transaction> periodTxs = filterTxs(
            transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end), req);

        BigDecimal income = sumType(periodTxs, TransactionType.INCOME);
        BigDecimal expense = sumType(periodTxs, TransactionType.EXPENSE);
        BigDecimal netSavings = income.subtract(expense);
        double savingsRate = computeSavingsRate(income, expense);

        // Previous month & YoY comparison
        LocalDate prevStart = start.minusMonths(1);
        LocalDate prevEnd = prevStart.withDayOfMonth(prevStart.lengthOfMonth());
        List<Transaction> prevTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, prevStart, prevEnd);
        BigDecimal prevIncome = sumType(prevTxs, TransactionType.INCOME);
        BigDecimal prevExpense = sumType(prevTxs, TransactionType.EXPENSE);
        BigDecimal prevNet = prevIncome.subtract(prevExpense);

        LocalDate yoyStart = start.minusYears(1);
        LocalDate yoyEnd = end.minusYears(1);
        List<Transaction> yoyTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, yoyStart, yoyEnd);
        BigDecimal yoyExpense = sumType(yoyTxs, TransactionType.EXPENSE);

        // Opening & Closing balance derivation from current balances
        BigDecimal currentNetBalances = currentAccountsBalance(userId, curr);
        LocalDate today = LocalDate.now();
        BigDecimal closingBalance = currentNetBalances;
        if (end.isBefore(today)) {
            List<Transaction> afterEnd = transactionRepository.findAllActiveInPeriodWithDetails(userId, end.plusDays(1), today);
            BigDecimal netAfter = sumType(afterEnd, TransactionType.INCOME).subtract(sumType(afterEnd, TransactionType.EXPENSE));
            closingBalance = currentNetBalances.subtract(netAfter);
        }
        BigDecimal openingBalance = closingBalance.subtract(netSavings);

        List<ReportDtos.KpiCard> kpis = List.of(
            kpi("income", "Total Income", income, curr, deltaPct(income, prevIncome), true, "vs prev period"),
            kpi("expense", "Total Expenses", expense, curr, deltaPct(expense, prevExpense), false,
                "YoY delta: " + formatDeltaString(deltaPct(expense, yoyExpense))),
            kpi("net-savings", "Net Savings", netSavings, curr, deltaPct(netSavings, prevNet), true, "Inflows minus outflows"),
            new ReportDtos.KpiCard("savings-rate", "Savings Rate", BigDecimal.valueOf(savingsRate),
                savingsRate + "%", null, savingsRate >= 20 ? "UP" : "DOWN", savingsRate >= 20, "Target: >= 20%"),
            kpi("opening-bal", "Opening Balance", openingBalance, curr, null, true, "Start of " + start),
            kpi("closing-bal", "Closing Balance", closingBalance, curr, deltaPct(closingBalance, openingBalance), true, "End of " + end)
        );

        // Category breakdown (Donut) & Waterfall chart
        List<ReportDtos.ChartPoint> catPoints = categoryBreakdownPoints(periodTxs);
        List<ReportDtos.ChartPoint> waterfallPoints = List.of(
            pt("Opening Balance", openingBalance, null, null, "#6366F1", null, null),
            pt("+ Income", income, null, null, "#10B981", null, "INCOME"),
            pt("- Expenses", expense.negate(), null, null, "#F43F5E", null, "EXPENSE"),
            pt("= Closing Balance", closingBalance, null, null, "#0EA5E9", null, null)
        );
        List<ReportDtos.ChartPoint> dailyPoints = dailyTrendPoints(periodTxs, start, end);
        List<ReportDtos.ChartPoint> weekdayHeatmap = weekdayHeatmapPoints(periodTxs);

        List<ReportDtos.ChartSeriesData> charts = List.of(
            new ReportDtos.ChartSeriesData("category-donut", "Expense Allocation by Category", "DONUT", catPoints),
            new ReportDtos.ChartSeriesData("waterfall", "Cashflow Waterfall (Opening to Closing)", "WATERFALL", waterfallPoints),
            new ReportDtos.ChartSeriesData("daily-trend", "Daily Income vs Expense", "AREA", dailyPoints),
            new ReportDtos.ChartSeriesData("weekday-heat", "Day-of-Week Spend Intensity", "HEATMAP", weekdayHeatmap)
        );

        List<ReportDtos.TableRow> catRows = catPoints.stream()
            .map(p -> {
                double share = expense.compareTo(BigDecimal.ZERO) > 0
                    ? p.value().multiply(HUNDRED).divide(expense, 1, RoundingMode.HALF_UP).doubleValue() : 0.0;
                return new ReportDtos.TableRow(
                    List.of(p.label(), fmt(p.value(), curr), share + "%"),
                    false, p.categoryId()
                );
            })
            .toList();

        ReportDtos.ReportTable catTable = new ReportDtos.ReportTable(
            "cat-summary", "Category Breakdown",
            List.of("Category", "Amount", "Share of Spend"),
            catRows,
            List.of("Total Expenses", fmt(expense, curr), "100%")
        );

        ReportDtos.ReportTable yoyTable = new ReportDtos.ReportTable(
            "period-comparison", "Period Comparison (Current vs Previous Month vs Last Year)",
            List.of("Metric", "Current Period", "Previous Month", "Same Period Last Year"),
            List.of(
                new ReportDtos.TableRow(List.of("Income", fmt(income, curr), fmt(prevIncome, curr), fmt(sumType(yoyTxs, TransactionType.INCOME), curr)), false, null),
                new ReportDtos.TableRow(List.of("Expenses", fmt(expense, curr), fmt(prevExpense, curr), fmt(yoyExpense, curr)), false, null),
                new ReportDtos.TableRow(List.of("Net Savings", fmt(netSavings, curr), fmt(prevNet, curr), fmt(sumType(yoyTxs, TransactionType.INCOME).subtract(yoyExpense), curr)), true, null)
            ),
            null
        );

        List<String> insights = buildStatementInsights(income, expense, prevExpense, savingsRate, catPoints, curr);
        List<String> tips = List.of(
            savingsRate < 20
                ? "Your savings rate is below 20%. Automate a 10% transfer on salary day toward high-priority goals."
                : "Strong savings discipline (" + savingsRate + "%). Consider deploying surplus into index funds or debt prepayment.",
            catPoints.isEmpty() ? "Log categorized expenses consistently to unlock granular leak detection."
                : "Largest spend category is " + catPoints.get(0).label() + " (" + fmt(catPoints.get(0).value(), curr) + "). Set a soft alert cap at 80%.",
            "Review upcoming recurring bills to keep available checking balances comfortably above projected outflows."
        );

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "MONTHLY_STATEMENT",
                "Monthly Financial Statement",
                "Comprehensive income, expense, balance bridge & category performance",
                user.getFullName(), curr, start + " to " + end, start, end, Instant.now(),
                "Converted at FinTrack canonical FX rates to " + curr + ". Soft-deleted and transfer entries are excluded from expense totals."
            ),
            kpis, insights, charts, List.of(catTable, yoyTable), tips, periodTxs
        );
    }

    private ReportDtos.ReportResponse buildAnnualSummary(User user, int year) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        List<Transaction> txs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end);
        List<Transaction> prevYearTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start.minusYears(1), end.minusYears(1));

        BigDecimal totalIncome = sumType(txs, TransactionType.INCOME);
        BigDecimal totalExpense = sumType(txs, TransactionType.EXPENSE);
        BigDecimal totalSaved = totalIncome.subtract(totalExpense);
        BigDecimal prevSaved = sumType(prevYearTxs, TransactionType.INCOME).subtract(sumType(prevYearTxs, TransactionType.EXPENSE));

        List<ReportDtos.TableRow> monthlyRows = new ArrayList<>();
        List<ReportDtos.ChartPoint> monthlyBars = new ArrayList<>();
        String bestMonth = "—";
        BigDecimal bestNet = null;
        String worstMonth = "—";
        BigDecimal worstNet = null;

        for (int m = 1; m <= 12; m++) {
            final int monthNum = m;
            List<Transaction> mTxs = txs.stream().filter(t -> t.getTransactionDate().getMonthValue() == monthNum).toList();
            BigDecimal mInc = sumType(mTxs, TransactionType.INCOME);
            BigDecimal mExp = sumType(mTxs, TransactionType.EXPENSE);
            BigDecimal mNet = mInc.subtract(mExp);
            double rate = computeSavingsRate(mInc, mExp);
            String label = YearMonth.of(year, m).getMonth().getDisplayName(TextStyle.SHORT, Locale.US);

            if (bestNet == null || mNet.compareTo(bestNet) > 0) { bestNet = mNet; bestMonth = label; }
            if (worstNet == null || mNet.compareTo(worstNet) < 0) { worstNet = mNet; worstMonth = label; }

            monthlyRows.add(new ReportDtos.TableRow(
                List.of(label + " " + year, fmt(mInc, curr), fmt(mExp, curr), fmt(mNet, curr), rate + "%"),
                false, null
            ));
            monthlyBars.add(pt(label, mInc, mExp, mNet, "#4F46E5", null, null));
        }

        List<ReportDtos.ChartPoint> topCats = categoryBreakdownPoints(txs);
        List<ReportDtos.KpiCard> kpis = List.of(
            kpi("annual-income", "Annual Income", totalIncome, curr, null, true, "FY " + year),
            kpi("annual-expense", "Annual Expenses", totalExpense, curr, null, false, "FY " + year),
            kpi("annual-saved", "Total Saved", totalSaved, curr, deltaPct(totalSaved, prevSaved), true, "YoY savings growth"),
            new ReportDtos.KpiCard("best-month", "Best Month", bestNet != null ? bestNet : BigDecimal.ZERO, bestMonth, null, "UP", true, "Highest net surplus"),
            new ReportDtos.KpiCard("worst-month", "Challenging Month", worstNet != null ? worstNet : BigDecimal.ZERO, worstMonth, null, "DOWN", false, "Lowest net surplus")
        );

        ReportDtos.ReportTable table = new ReportDtos.ReportTable(
            "annual-table", "Month-by-Month Ledger (" + year + ")",
            List.of("Month", "Income", "Expense", "Net Saved", "Savings Rate"),
            monthlyRows,
            List.of("Total " + year, fmt(totalIncome, curr), fmt(totalExpense, curr), fmt(totalSaved, curr), computeSavingsRate(totalIncome, totalExpense) + "%")
        );

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "ANNUAL_SUMMARY",
                "Annual Financial Summary (" + year + ")",
                "12-month cashflow ledger, top expense categories, and YoY savings trajectory",
                user.getFullName(), curr, "Jan " + year + " - Dec " + year, start, end, Instant.now(),
                "Aggregated across all 12 calendar months of " + year + " in " + curr + "."
            ),
            kpis,
            List.of(
                "Total annual savings reached " + fmt(totalSaved, curr) + " across " + txs.size() + " transactions.",
                "Strongest net month was " + bestMonth + "; tightest month was " + worstMonth + ".",
                topCats.isEmpty() ? "No expense categories recorded yet." : "Top annual expense driver: " + topCats.get(0).label() + " (" + fmt(topCats.get(0).value(), curr) + ")."
            ),
            List.of(
                new ReportDtos.ChartSeriesData("annual-bars", "Monthly Income vs Expense", "STACKED_BAR", monthlyBars),
                new ReportDtos.ChartSeriesData("annual-cats", "Annual Category Mix", "DONUT", topCats)
            ),
            List.of(table),
            List.of(
                "Compare " + worstMonth + " against " + bestMonth + " to pinpoint seasonal spikes and pre-fund them monthly.",
                "Lock in your best month's savings rate by scheduling an automatic recurring transfer right after payday.",
                "Audit the top 3 categories in this table for annual subscription or vendor discounts."
            ),
            txs
        );
    }

    private ReportDtos.ReportResponse buildCategoryDeepDive(User user, LocalDate start, LocalDate end, UUID categoryId) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        List<Transaction> periodTxs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end);

        Category targetCat = null;
        if (categoryId != null) {
            targetCat = categoryRepository.findByIdAndUserId(categoryId, userId).orElse(null);
        }
        if (targetCat == null) {
            // Default to highest spending category
            targetCat = periodTxs.stream()
                .filter(t -> t.getType() == TransactionType.EXPENSE && t.getCategory() != null)
                .collect(Collectors.groupingBy(Transaction::getCategory,
                    Collectors.reducing(BigDecimal.ZERO, Transaction::getConvertedAmount, BigDecimal::add)))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
        }
        final UUID resolvedCatId = targetCat != null ? targetCat.getId() : null;
        String catName = targetCat != null ? targetCat.getName() : "All Expenses";

        List<Transaction> catTxs = periodTxs.stream()
            .filter(t -> t.getType() == TransactionType.EXPENSE)
            .filter(t -> resolvedCatId == null || (t.getCategory() != null && resolvedCatId.equals(t.getCategory().getId())))
            .toList();

        BigDecimal total = sumType(catTxs, TransactionType.EXPENSE);
        BigDecimal avgTicket = catTxs.isEmpty() ? BigDecimal.ZERO
            : total.divide(BigDecimal.valueOf(catTxs.size()), 2, RoundingMode.HALF_UP);

        // 6-month trend
        List<ReportDtos.ChartPoint> trendPoints = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = YearMonth.from(end).minusMonths(i);
            BigDecimal sum = transactionRepository.sumExpensesByPeriodAndCategory(userId, ym.atDay(1), ym.atEndOfMonth(), resolvedCatId);
            trendPoints.add(pt(ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.US), sum, null, null, "#6366F1", null, null));
        }

        // Budget vs Actual gauge
        BigDecimal budgetLimit = budgetService.listByPeriod(userId, end.getMonthValue(), end.getYear()).stream()
            .filter(b -> resolvedCatId != null && resolvedCatId.equals(b.categoryId()))
            .map(BudgetResponse::amountLimit)
            .findFirst().orElse(BigDecimal.ZERO);

        List<ReportDtos.ChartPoint> weekdayPts = weekdayHeatmapPoints(catTxs);
        List<ReportDtos.KpiCard> kpis = List.of(
            kpi("cat-spend", catName + " Spend", total, curr, null, false, catTxs.size() + " transactions"),
            kpi("avg-ticket", "Average Ticket Size", avgTicket, curr, null, true, "Per transaction average"),
            new ReportDtos.KpiCard("tx-freq", "Frequency", BigDecimal.valueOf(catTxs.size()), catTxs.size() + " txns", null, "FLAT", true, "In selected window"),
            kpi("cat-budget", "Monthly Budget Cap", budgetLimit, curr, null, true, budgetLimit.compareTo(BigDecimal.ZERO) > 0 ? "Actual vs cap tracked" : "No cap set")
        );

        List<ReportDtos.ChartSeriesData> charts = List.of(
            new ReportDtos.ChartSeriesData("cat-6m-trend", catName + " — 6-Month Spend Trend", "AREA", trendPoints),
            new ReportDtos.ChartSeriesData("cat-dow", "Day-of-Week Spend Pattern", "BAR", weekdayPts),
            new ReportDtos.ChartSeriesData("cat-gauge", "Budget vs Actual", "GAUGE",
                List.of(pt(catName, total, budgetLimit, budgetLimit, "#F59E0B", resolvedCatId != null ? resolvedCatId.toString() : null, null)))
        );

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "CATEGORY_DEEP_DIVE",
                "Category Deep-Dive: " + catName,
                "6-month trajectory, ticket size, day-of-week pattern & merchant drivers",
                user.getFullName(), curr, start + " to " + end, start, end, Instant.now(),
                "Includes all active expense entries matched to " + catName + "."
            ),
            kpis,
            List.of(
                catName + " recorded " + catTxs.size() + " purchases totaling " + fmt(total, curr) + " (avg " + fmt(avgTicket, curr) + ").",
                weekdayPts.stream().max(Comparator.comparing(ReportDtos.ChartPoint::value))
                    .map(p -> "Peak spending day is " + p.label() + " (" + fmt(p.value(), curr) + ").")
                    .orElse("Add more transactions to uncover day-of-week patterns.")
            ),
            charts,
            List.of(),
            List.of(
                "Trim the top repeat merchant in " + catName + " by 15% to save " + fmt(total.multiply(new BigDecimal("0.15")), curr) + " next cycle.",
                "Set a dedicated category budget cap if none is configured."
            ),
            catTxs
        );
    }

    private ReportDtos.ReportResponse buildCashFlowReport(User user, LocalDate start, LocalDate end) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        List<Transaction> txs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end);
        BigDecimal inflow = sumType(txs, TransactionType.INCOME);
        BigDecimal outflow = sumType(txs, TransactionType.EXPENSE);
        BigDecimal currentBalance = currentAccountsBalance(userId, curr);

        List<RecurringRule> rules = recurringRuleRepository.findByUserIdOrderByNextDueDateAsc(userId)
            .stream().filter(RecurringRule::isActive).toList();

        BigDecimal proj30 = projectBalance(currentBalance, rules, 30, curr);
        BigDecimal proj60 = projectBalance(currentBalance, rules, 60, curr);
        BigDecimal proj90 = projectBalance(currentBalance, rules, 90, curr);

        List<ReportDtos.ChartPoint> flowSeries = new ArrayList<>();
        flowSeries.add(pt("Now", currentBalance, inflow, outflow, "#4F46E5", null, null));
        flowSeries.add(pt("+30d Proj", proj30, null, null, "#0EA5E9", null, null));
        flowSeries.add(pt("+60d Proj", proj60, null, null, "#10B981", null, null));
        flowSeries.add(pt("+90d Proj", proj90, null, null, "#8B5CF6", null, null));

        ReportDtos.ReportTable projTable = new ReportDtos.ReportTable(
            "cashflow-proj-table", "30 / 60 / 90-Day Cash Balance Forecast",
            List.of("Horizon", "Projected Cash Balance", "Delta vs Today", "Recurring Rules Active"),
            List.of(
                new ReportDtos.TableRow(List.of("Current Cash Balance", fmt(currentBalance, curr), "0%", String.valueOf(rules.size())), false, null),
                new ReportDtos.TableRow(List.of("30 Days Out", fmt(proj30, curr), formatDeltaString(deltaPct(proj30, currentBalance)), String.valueOf(rules.size())), false, null),
                new ReportDtos.TableRow(List.of("60 Days Out", fmt(proj60, curr), formatDeltaString(deltaPct(proj60, currentBalance)), String.valueOf(rules.size())), false, null),
                new ReportDtos.TableRow(List.of("90 Days Out", fmt(proj90, curr), formatDeltaString(deltaPct(proj90, currentBalance)), String.valueOf(rules.size())), true, null)
            ),
            null
        );

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "CASH_FLOW",
                "Cash Flow & 90-Day Balance Forecast",
                "Historical inflows/outflows paired with recurring-rule balance forecast",
                user.getFullName(), curr, start + " to " + end, start, end, Instant.now(),
                "Projects 30/60/90-day balances by simulating scheduled recurring incomes, bills, and SIPs from current account balances."
            ),
            List.of(
                kpi("cf-in", "Period Inflows", inflow, curr, null, true, "Total credits"),
                kpi("cf-out", "Period Outflows", outflow, curr, null, false, "Total debits"),
                kpi("cf-now", "Current Balance", currentBalance, curr, null, true, "All active wallets"),
                kpi("cf-90", "90-Day Projected", proj90, curr, deltaPct(proj90, currentBalance), proj90.compareTo(currentBalance) >= 0, "Projection based on active recurring rules")
            ),
            List.of(
                "Net cash flow over the selected period was " + fmt(inflow.subtract(outflow), curr) + ".",
                "Based on " + rules.size() + " active recurring schedules/bills, your 90-day projected balance is " + fmt(proj90, curr) + " (projection)."
            ),
            List.of(
                new ReportDtos.ChartSeriesData("cf-daily", "Historical Inflow vs Outflow", "AREA", dailyTrendPoints(txs, start, end)),
                new ReportDtos.ChartSeriesData("cf-forecast", "Projected Balance Trajectory (30/60/90d)", "BAR", flowSeries)
            ),
            List.of(projTable),
            List.of(
                "Keep recurring salary inflows and fixed bills up-to-date for tighter 90-day cash forecast accuracy.",
                proj90.compareTo(currentBalance) < 0
                    ? "Projected cash balance trends downward over 90 days — audit discretionary recurring subscriptions."
                    : "Healthy upward cash trend — consider sweeping surplus above 3-month living needs into savings goals."
            ),
            txs
        );
    }

    private ReportDtos.ReportResponse buildBudgetPerformance(User user, int month, int year) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        List<BudgetResponse> budgets = budgetService.listByPeriod(userId, month, year);

        BigDecimal totalLimit = budgets.stream().map(BudgetResponse::amountLimit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSpent = budgets.stream().map(BudgetResponse::spentAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal variance = totalLimit.subtract(totalSpent);

        // Compute streak of consecutive months with zero EXCEEDED budgets across last 6 months
        int underBudgetStreak = 0;
        for (int i = 0; i < 6; i++) {
            YearMonth ym = YearMonth.of(year, month).minusMonths(i);
            List<BudgetResponse> past = budgetService.listByPeriod(userId, ym.getMonthValue(), ym.getYear());
            if (!past.isEmpty() && past.stream().noneMatch(b -> "EXCEEDED".equals(b.status()))) {
                underBudgetStreak++;
            } else {
                break;
            }
        }

        List<ReportDtos.ChartPoint> gaugePoints = budgets.stream()
            .map(b -> pt(
                b.categoryName() != null ? b.categoryName() : "Overall",
                b.spentAmount(),
                b.amountLimit(),
                b.amountLimit(),
                "EXCEEDED".equals(b.status()) ? "#F43F5E" : ("WARNING".equals(b.status()) ? "#F59E0B" : "#10B981"),
                b.categoryId() != null ? b.categoryId().toString() : null,
                null
            ))
            .toList();

        List<ReportDtos.TableRow> rows = budgets.stream()
            .map(b -> {
                BigDecimal diff = b.amountLimit().subtract(b.spentAmount());
                return new ReportDtos.TableRow(
                    List.of(
                        b.categoryName() != null ? b.categoryName() : "Overall Budget",
                        fmt(b.amountLimit(), curr),
                        fmt(b.spentAmount(), curr),
                        fmt(diff, curr),
                        b.utilizationPercent() + "% (" + b.status() + ")"
                    ),
                    false, b.categoryId() != null ? b.categoryId().toString() : null
                );
            })
            .toList();

        long overCount = budgets.stream().filter(b -> "EXCEEDED".equals(b.status())).count();
        LocalDate start = YearMonth.of(year, month).atDay(1);
        LocalDate end = YearMonth.of(year, month).atEndOfMonth();
        List<Transaction> txs = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end);

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "BUDGET_PERFORMANCE",
                "Budget Performance Report",
                "Per-category budget vs actuals, variance %, and discipline streaks",
                user.getFullName(), curr, start + " to " + end, start, end, Instant.now(),
                "Compares budgeted monthly limits against active non-deleted expense transactions."
            ),
            List.of(
                kpi("b-limit", "Total Budgeted", totalLimit, curr, null, true, budgets.size() + " active budgets"),
                kpi("b-spent", "Actual Spend", totalSpent, curr, null, overCount == 0, "Across budgeted categories"),
                kpi("b-var", "Remaining Headroom", variance, curr, null, variance.compareTo(BigDecimal.ZERO) >= 0, "Positive = under budget"),
                new ReportDtos.KpiCard("b-streak", "Under-Budget Streak", BigDecimal.valueOf(underBudgetStreak),
                    underBudgetStreak + " mo", null, underBudgetStreak > 0 ? "UP" : "FLAT", underBudgetStreak > 0, "Zero overspends")
            ),
            List.of(
                overCount == 0
                    ? "All " + budgets.size() + " budgets are on track for this period!"
                    : overCount + " budget(s) exceeded their cap. Top overspend categories appear in red below.",
                "Current consecutive under-budget streak: " + underBudgetStreak + " month(s)."
            ),
            List.of(
                new ReportDtos.ChartSeriesData("budget-bars", "Budget Limit vs Actual", "BAR", gaugePoints),
                new ReportDtos.ChartSeriesData("budget-gauges", "Category Utilization", "GAUGE", gaugePoints)
            ),
            List.of(new ReportDtos.ReportTable(
                "budget-perf-table", "Category Budget Variance",
                List.of("Category", "Limit", "Actual", "Variance", "Utilization"),
                rows,
                List.of("Totals", fmt(totalLimit, curr), fmt(totalSpent, curr), fmt(variance, curr), "")
            )),
            List.of(
                "Reallocate unused headroom from underspent categories into categories hitting >85% early.",
                "Enable 80% warning notifications so weekend spikes don't breach monthly caps."
            ),
            txs
        );
    }

    private ReportDtos.ReportResponse buildNetWorthReport(User user) {
        Phase5Dtos.NetWorthSummaryResponse nw = wealthService.getNetWorth(user.getId());
        String curr = nw.currency();

        List<ReportDtos.ChartPoint> mix = new ArrayList<>();
        mix.add(pt("Liquid Wallets", nw.accountsTotal(), null, null, "#4F46E5", null, null));
        for (Phase5Dtos.AssetResponse a : nw.assets()) {
            mix.add(pt(a.name() + " (" + a.assetType() + ")", a.convertedValue(), null, null, "#10B981", null, null));
        }
        if (nw.totalLiabilities().compareTo(BigDecimal.ZERO) > 0) {
            mix.add(pt("Debt & Liabilities", nw.totalLiabilities(), null, null, "#F43F5E", null, null));
        }

        List<ReportDtos.ChartPoint> timeline = nw.timeline().stream()
            .map(p -> pt(p.label(), p.netWorth(), p.totalAssets(), p.totalLiabilities(), "#6366F1", null, null))
            .toList();

        ReportDtos.ReportTable assetTable = new ReportDtos.ReportTable(
            "nw-table", "Assets & Liabilities Breakdown",
            List.of("Item", "Classification", "Converted Balance"),
            nw.assets().stream()
                .map(a -> new ReportDtos.TableRow(List.of(a.name(), a.assetType(), fmt(a.convertedValue(), curr)), false, null))
                .toList(),
            List.of("Net Worth", fmt(nw.totalAssets(), curr) + " - " + fmt(nw.totalLiabilities(), curr), fmt(nw.netWorth(), curr))
        );

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "NET_WORTH",
                "Net Worth & Asset Allocation Report",
                "Total assets minus credit card & loan liabilities over time",
                user.getFullName(), curr, "As of " + LocalDate.now(), LocalDate.now().withDayOfMonth(1), LocalDate.now(), Instant.now(),
                "Combines active wallets + tracked assets minus current credit card balances and remaining loan principal."
            ),
            List.of(
                kpi("nw-total", "Net Worth", nw.netWorth(), curr, null, nw.netWorth().compareTo(BigDecimal.ZERO) >= 0, "Assets - Liabilities"),
                kpi("nw-assets", "Total Assets", nw.totalAssets(), curr, null, true, "Wallets + investments"),
                kpi("nw-liab", "Total Liabilities", nw.totalLiabilities(), curr, null, false, "Cards + loans")
            ),
            List.of(
                "Total assets stand at " + fmt(nw.totalAssets(), curr) + " against " + fmt(nw.totalLiabilities(), curr) + " in debt.",
                nw.netWorth().compareTo(BigDecimal.ZERO) >= 0 ? "Positive net worth position." : "Net worth is negative — prioritize high-APR debt reduction."
            ),
            List.of(
                new ReportDtos.ChartSeriesData("nw-donut", "Asset & Liability Composition", "DONUT", mix),
                new ReportDtos.ChartSeriesData("nw-timeline", "Monthly Net Worth Progression", "AREA", timeline)
            ),
            List.of(assetTable),
            List.of("Record investment and gold updates monthly to build an accurate long-term net-worth curve."),
            List.of()
        );
    }

    private ReportDtos.ReportResponse buildDebtAndCreditReport(User user) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        List<Phase4Dtos.CreditCardResponse> cards = cardAndLoanService.listCards(userId);
        List<Phase4Dtos.LoanResponse> loans = cardAndLoanService.listLoans(userId);

        BigDecimal totalLimit = cards.stream().map(Phase4Dtos.CreditCardResponse::creditLimit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCardDebt = cards.stream().map(Phase4Dtos.CreditCardResponse::currentBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalLoanDebt = loans.stream().map(Phase4Dtos.LoanResponse::remainingPrincipal).reduce(BigDecimal.ZERO, BigDecimal::add);
        double avgUtil = totalLimit.compareTo(BigDecimal.ZERO) > 0
            ? totalCardDebt.multiply(HUNDRED).divide(totalLimit, 1, RoundingMode.HALF_UP).doubleValue() : 0.0;

        List<ReportDtos.TableRow> rows = new ArrayList<>();
        cards.forEach(c -> rows.add(new ReportDtos.TableRow(
            List.of(c.name() + " ••••" + c.lastFour(), "Credit Card", fmt(c.currentBalance(), c.currency()), c.utilizationPercent() + "% util"), false, null
        )));
        loans.forEach(l -> rows.add(new ReportDtos.TableRow(
            List.of(l.name(), l.lender() != null ? l.lender() : "Loan/EMI", fmt(l.remainingPrincipal(), l.currency()), l.annualInterestRate() + "% APR"), false, null
        )));

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "DEBT_CREDIT",
                "Debt, Credit Utilization & EMI Report",
                "Credit card utilization health, active loan principals & amortization exposure",
                user.getFullName(), curr, "Current Obligations", LocalDate.now().withDayOfMonth(1), LocalDate.now(), Instant.now(),
                "Tracks revolving credit utilization and amortizing loan principals."
            ),
            List.of(
                kpi("card-debt", "Credit Card Balances", totalCardDebt, curr, null, false, avgUtil + "% overall utilization"),
                kpi("loan-debt", "Remaining Loan Principal", totalLoanDebt, curr, null, false, loans.size() + " active loan(s)"),
                new ReportDtos.KpiCard("util-pct", "Credit Utilization", BigDecimal.valueOf(avgUtil), avgUtil + "%", null, avgUtil > 30 ? "UP" : "DOWN", avgUtil <= 30, "Recommended: < 30%")
            ),
            List.of(
                avgUtil > 30
                    ? "Credit utilization is " + avgUtil + "% (>30% threshold), which can dampen credit scores."
                    : "Credit utilization is healthy at " + avgUtil + "%."
            ),
            List.of(new ReportDtos.ChartSeriesData("debt-bar", "Obligations Breakdown", "BAR",
                rows.stream().map(r -> pt(r.cells().get(0), BigDecimal.ONE, null, null, "#F43F5E", null, null)).toList())),
            List.of(new ReportDtos.ReportTable("debt-table", "Cards & Loans Ledger",
                List.of("Facility", "Type/Lender", "Balance", "Rate / Utilization"), rows, null)),
            List.of("Pay extra toward the highest-APR loan first using the EMI prepayment simulator in Bills, Cards & Loans."),
            List.of()
        );
    }

    private ReportDtos.ReportResponse buildSubscriptionsAndBillsReport(User user) {
        UUID userId = user.getId();
        Phase4Dtos.SubscriptionSummaryResponse subs = billService.detectSubscriptions(userId);
        List<Phase4Dtos.BillResponse> bills = billService.listBills(userId);
        String curr = subs.currency();
        long hikes = subs.items().stream().filter(Phase4Dtos.SubscriptionItem::priceHiked).count();

        List<ReportDtos.TableRow> rows = subs.items().stream()
            .map(s -> new ReportDtos.TableRow(
                List.of(s.merchant(), fmt(s.monthlyCost(), curr), fmt(s.annualCost(), curr),
                    s.priceHiked() ? "PRICE HIKE" : s.status()),
                false, null
            ))
            .toList();

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "SUBSCRIPTIONS_BILLS",
                "Subscriptions & Upcoming Bills Report",
                "Recurring commitments, annualized run-rate, price hikes & due schedule",
                user.getFullName(), curr, "Current Active Commitments", LocalDate.now(), LocalDate.now().plusDays(30), Instant.now(),
                "Combines explicit bill rules with pattern-detected recurring charges from 12-month history."
            ),
            List.of(
                kpi("sub-m", "Monthly Recurring", subs.totalMonthlyCost(), curr, null, false, subs.activeCount() + " active services"),
                kpi("sub-y", "Annualized Cost", subs.totalAnnualCost(), curr, null, false, "12-month projection"),
                new ReportDtos.KpiCard("sub-hikes", "Price Hike Alerts", BigDecimal.valueOf(hikes), hikes + " flagged", null, hikes > 0 ? "UP" : "FLAT", hikes == 0, "Detected >5% increase"),
                new ReportDtos.KpiCard("bills-due", "Upcoming Bills", BigDecimal.valueOf(bills.size()), bills.size() + " bills", null, "FLAT", true, "Tracked in calendar")
            ),
            List.of(
                "Recurring subscriptions cost " + fmt(subs.totalMonthlyCost(), curr) + "/month (" + fmt(subs.totalAnnualCost(), curr) + "/year).",
                hikes > 0 ? hikes + " subscription(s) increased in price compared to previous billing." : "No unexpected subscription price hikes detected."
            ),
            List.of(new ReportDtos.ChartSeriesData("subs-pie", "Annualized Subscription Cost", "DONUT",
                subs.items().stream().map(s -> pt(s.merchant(), s.annualCost(), null, null, "#6366F1", null, null)).toList())),
            List.of(new ReportDtos.ReportTable("subs-table", "Recurring Commitments",
                List.of("Service / Bill", "Monthly Cost", "Annual Cost", "Status"), rows,
                List.of("Total Active", fmt(subs.totalMonthlyCost(), curr), fmt(subs.totalAnnualCost(), curr), ""))),
            List.of("Cancel low-usage subscriptions with one tap in Bills, Cards & Loans to boost monthly Safe-to-Spend."),
            List.of()
        );
    }

    private ReportDtos.ReportResponse buildTaxIndiaReport(User user, int year) {
        Phase6Dtos.TaxSummaryResponse tax = taxService.getSummary(user.getId(), year);
        String curr = tax.currency();

        List<ReportDtos.TableRow> rows = tax.sections().stream()
            .map(s -> new ReportDtos.TableRow(
                List.of(s.sectionCode(), fmt(s.claimedAmount(), curr), fmt(s.limitAmount(), curr), fmt(s.remainingHeadroom(), curr), s.utilizationPercent() + "%"),
                false, null
            ))
            .toList();

        List<ReportDtos.ChartPoint> taxChartPoints = tax.sections().stream()
            .map(s -> pt(s.sectionCode(), s.claimedAmount(), s.limitAmount(), s.limitAmount(), "#10B981", null, null))
            .toList();

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "TAX_INDIA",
                "India Tax Deductions Report (FY " + year + ")",
                "Chapter VI-A & Housing exemptions vs statutory annual limits",
                user.getFullName(), curr, "Calendar/FY " + year, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), Instant.now(),
                "Aggregates transactions tagged with 80C, 80D, HRA, 80CCD(1B), or 24(b)."
            ),
            List.of(
                kpi("tax-total", "Total Eligible Claimed", tax.totalTaggedDeductions(), curr, null, true, "All tagged sections"),
                new ReportDtos.KpiCard("tax-items", "Tagged Receipts", BigDecimal.valueOf(tax.transactions().size()),
                    tax.transactions().size() + " entries", null, "FLAT", true, "Included in CSV/PDF")
            ),
            List.of("Tagged " + fmt(tax.totalTaggedDeductions(), curr) + " across " + tax.transactions().size() + " tax-eligible transactions in " + year + "."),
            List.of(new ReportDtos.ChartSeriesData("tax-bars", "Deductions Claimed vs Statutory Limits", "BAR", taxChartPoints)),
            List.of(new ReportDtos.ReportTable("tax-table", "Section-Wise Deduction Headroom",
                List.of("Section", "Claimed", "Statutory Limit", "Remaining Room", "Utilization"), rows, null)),
            List.of("Maximize unused 80C/80CCD(1B) headroom before March 31 to lower taxable slab liability."),
            List.of()
        );
    }

    private ReportDtos.ReportResponse buildSharedExpensesReport(User user) {
        List<SplitDtos.GroupResponse> groups = splitService.listGroups(user.getId());
        String curr = user.getDefaultCurrency();
        BigDecimal totalShared = groups.stream().map(SplitDtos.GroupResponse::totalSpent).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ReportDtos.TableRow> rows = new ArrayList<>();
        for (SplitDtos.GroupResponse g : groups) {
            String balances = g.balances().stream()
                .map(b -> b.member() + ": " + fmt(b.netBalance(), g.currency()))
                .collect(Collectors.joining(", "));
            rows.add(new ReportDtos.TableRow(
                List.of(g.name(), String.valueOf(g.members().size()), fmt(g.totalSpent(), g.currency()), balances),
                false, null
            ));
        }

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "SHARED_EXPENSES",
                "Shared Expenses & Group Settlement Report",
                "Group totals, net member positions, and minimal-transfer settle-up ledger",
                user.getFullName(), curr, "All Active Split Groups", LocalDate.now().withDayOfMonth(1), LocalDate.now(), Instant.now(),
                "Computes net balances across equal, percent, and exact split entries minus recorded settlements."
            ),
            List.of(
                kpi("split-total", "Total Shared Spend", totalShared, curr, null, true, groups.size() + " split group(s)"),
                new ReportDtos.KpiCard("split-groups", "Active Groups", BigDecimal.valueOf(groups.size()),
                    groups.size() + " groups", null, "FLAT", true, "With live balances")
            ),
            List.of("Tracking " + groups.size() + " shared expense group(s) with " + fmt(totalShared, curr) + " cumulative spend."),
            List.of(new ReportDtos.ChartSeriesData("split-bar", "Spend per Split Group", "BAR",
                groups.stream().map(g -> pt(g.name(), g.totalSpent(), null, null, "#6366F1", null, null)).toList())),
            List.of(new ReportDtos.ReportTable("split-table", "Group Balances",
                List.of("Group", "Members", "Total Spent", "Net Balances"), rows, null)),
            List.of("Use minimal-transfer UPI settle-up links in Splits & Tax to clear group debts in fewer payments."),
            List.of()
        );
    }

    private ReportDtos.ReportResponse buildCustomReport(
        User user,
        LocalDate start,
        LocalDate end,
        ReportDtos.ReportFilterRequest req
    ) {
        UUID userId = user.getId();
        String curr = user.getDefaultCurrency();
        List<Transaction> txs = filterTxs(transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end), req);

        BigDecimal income = sumType(txs, TransactionType.INCOME);
        BigDecimal expense = sumType(txs, TransactionType.EXPENSE);
        BigDecimal net = income.subtract(expense);
        double rate = computeSavingsRate(income, expense);

        List<ReportDtos.ChartPoint> catPoints = categoryBreakdownPoints(txs);
        List<ReportDtos.ChartSeriesData> charts = new ArrayList<>();
        List<String> requestedCharts = req.chartTypes() != null && !req.chartTypes().isEmpty()
            ? req.chartTypes() : List.of("DONUT", "AREA");

        if (requestedCharts.contains("DONUT")) {
            charts.add(new ReportDtos.ChartSeriesData("custom-donut", "Filtered Category Split", "DONUT", catPoints));
        }
        if (requestedCharts.contains("AREA")) {
            charts.add(new ReportDtos.ChartSeriesData("custom-area", "Filtered Cashflow Over Time", "AREA", dailyTrendPoints(txs, start, end)));
        }
        if (requestedCharts.contains("STACKED_BAR") || requestedCharts.contains("BAR")) {
            charts.add(new ReportDtos.ChartSeriesData("custom-bar", "Top Categories Comparison", "BAR", catPoints));
        }

        return assembleResponse(
            new ReportDtos.ReportMetadata(
                UUID.randomUUID().toString(), "CUSTOM",
                req.customTitle() != null && !req.customTitle().isBlank() ? req.customTitle() : "Custom Financial Report",
                "Filtered view (" + txs.size() + " matching transactions)",
                user.getFullName(), curr, start + " to " + end, start, end, Instant.now(),
                "Filtered dynamically by selected accounts, categories, tags, and custom date bounds."
            ),
            List.of(
                kpi("cust-in", "Filtered Income", income, curr, null, true, "Matching filters"),
                kpi("cust-out", "Filtered Expenses", expense, curr, null, false, "Matching filters"),
                kpi("cust-net", "Net Position", net, curr, null, net.compareTo(BigDecimal.ZERO) >= 0, "Savings rate: " + rate + "%")
            ),
            List.of("Custom query matched " + txs.size() + " transactions between " + start + " and " + end + "."),
            charts,
            List.of(),
            List.of("Save this custom configuration as a template for instant weekly or monthly email delivery."),
            txs
        );
    }

    // ---- Shared calculation & assembly helpers ----

    public static double computeSavingsRate(BigDecimal income, BigDecimal expense) {
        if (income == null || income.compareTo(BigDecimal.ZERO) <= 0) return 0.0;
        return income.subtract(expense)
            .multiply(HUNDRED)
            .divide(income, 1, RoundingMode.HALF_UP)
            .doubleValue();
    }

    public static Double deltaPct(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) == 0) return null;
        return current.subtract(previous)
            .multiply(HUNDRED)
            .divide(previous.abs(), 1, RoundingMode.HALF_UP)
            .doubleValue();
    }

    private BigDecimal projectBalance(BigDecimal starting, List<RecurringRule> rules, int horizonDays, String targetCurr) {
        LocalDate today = LocalDate.now();
        LocalDate horizon = today.plusDays(horizonDays);
        BigDecimal bal = starting;

        for (RecurringRule r : rules) {
            LocalDate cursor = r.getNextDueDate();
            int safety = 0;
            while (!cursor.isAfter(horizon) && safety++ < 120) {
                if (!cursor.isBefore(today)) {
                    BigDecimal amt = currencyService.convert(r.getAmount(), r.getCurrency(), targetCurr);
                    bal = r.getType() == TransactionType.INCOME ? bal.add(amt) : bal.subtract(amt);
                }
                cursor = switch (r.getFrequency()) {
                    case DAILY -> cursor.plusDays(1);
                    case WEEKLY -> cursor.plusWeeks(1);
                    case MONTHLY -> cursor.plusMonths(1);
                    case YEARLY -> cursor.plusYears(1);
                };
            }
        }
        return bal.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal currentAccountsBalance(UUID userId, String targetCurrency) {
        return accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId).stream()
            .map(a -> currencyService.convert(a.getBalance(), a.getCurrency(), targetCurrency))
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    }

    private List<Transaction> filterTxs(List<Transaction> list, ReportDtos.ReportFilterRequest req) {
        return list.stream()
            .filter(t -> req.accountIds() == null || req.accountIds().isEmpty()
                || (t.getAccount() != null && req.accountIds().contains(t.getAccount().getId())))
            .filter(t -> req.categoryIds() == null || req.categoryIds().isEmpty()
                || (t.getCategory() != null && req.categoryIds().contains(t.getCategory().getId())))
            .filter(t -> req.tags() == null || req.tags().isEmpty()
                || (t.getTags() != null && Arrays.stream(t.getTags().split(","))
                    .map(String::trim).anyMatch(req.tags()::contains)))
            .toList();
    }

    private BigDecimal sumType(List<Transaction> txs, TransactionType type) {
        return txs.stream()
            .filter(t -> t.getType() == type)
            .map(Transaction::getConvertedAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    }

    private List<ReportDtos.ChartPoint> categoryBreakdownPoints(List<Transaction> txs) {
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        Map<String, String> colors = new HashMap<>();
        Map<String, String> catIds = new HashMap<>();
        for (Transaction t : txs) {
            if (t.getType() != TransactionType.EXPENSE) continue;
            String name = t.getCategory() != null ? t.getCategory().getName() : "Uncategorized";
            totals.merge(name, t.getConvertedAmount(), BigDecimal::add);
            if (t.getCategory() != null) {
                colors.putIfAbsent(name, t.getCategory().getColor());
                catIds.putIfAbsent(name, t.getCategory().getId().toString());
            }
        }
        return totals.entrySet().stream()
            .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
            .map(e -> pt(e.getKey(), e.getValue(), null, null, colors.getOrDefault(e.getKey(), "#6366F1"), catIds.get(e.getKey()), e.getKey()))
            .toList();
    }

    private List<ReportDtos.ChartPoint> dailyTrendPoints(List<Transaction> txs, LocalDate start, LocalDate end) {
        long span = ChronoUnit.DAYS.between(start, end);
        boolean monthlyBucket = span > 62;
        Map<String, BigDecimal> incMap = new LinkedHashMap<>();
        Map<String, BigDecimal> expMap = new LinkedHashMap<>();

        for (Transaction t : txs) {
            String key = monthlyBucket
                ? YearMonth.from(t.getTransactionDate()).toString()
                : t.getTransactionDate().toString();
            if (t.getType() == TransactionType.INCOME) {
                incMap.merge(key, t.getConvertedAmount(), BigDecimal::add);
            } else if (t.getType() == TransactionType.EXPENSE) {
                expMap.merge(key, t.getConvertedAmount(), BigDecimal::add);
            }
        }
        TreeSet<String> keys = new TreeSet<>(incMap.keySet());
        keys.addAll(expMap.keySet());
        return keys.stream()
            .map(k -> pt(k, incMap.getOrDefault(k, BigDecimal.ZERO), expMap.getOrDefault(k, BigDecimal.ZERO), null, "#4F46E5", null, k))
            .toList();
    }

    private List<ReportDtos.ChartPoint> weekdayHeatmapPoints(List<Transaction> txs) {
        Map<DayOfWeek, BigDecimal> byDay = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : DayOfWeek.values()) byDay.put(d, BigDecimal.ZERO);
        for (Transaction t : txs) {
            if (t.getType() == TransactionType.EXPENSE) {
                DayOfWeek dow = t.getTransactionDate().getDayOfWeek();
                byDay.merge(dow, t.getConvertedAmount(), BigDecimal::add);
            }
        }
        return Arrays.stream(DayOfWeek.values())
            .map(d -> pt(d.getDisplayName(TextStyle.SHORT, Locale.US), byDay.get(d), null, null, "#6366F1", null, d.name()))
            .toList();
    }

    private ReportDtos.ReportResponse assembleResponse(
        ReportDtos.ReportMetadata metadata,
        List<ReportDtos.KpiCard> kpis,
        List<String> insights,
        List<ReportDtos.ChartSeriesData> charts,
        List<ReportDtos.ReportTable> tables,
        List<String> observations,
        List<Transaction> sourceTxs
    ) {
        List<ReportDtos.TransactionRowSummary> topTxs = sourceTxs.stream()
            .filter(t -> t.getType() != TransactionType.TRANSFER)
            .sorted(Comparator.comparing(Transaction::getConvertedAmount).reversed())
            .limit(10)
            .map(t -> new ReportDtos.TransactionRowSummary(
                t.getId(), t.getTransactionDate(),
                t.getMerchant() != null && !t.getMerchant().isBlank() ? t.getMerchant() : "—",
                t.getCategory() != null ? t.getCategory().getName() : "—",
                t.getAccount() != null ? t.getAccount().getName() : "—",
                t.getType().name(), t.getConvertedAmount(), metadata.currency()
            ))
            .toList();

        Map<String, List<Transaction>> byMerchant = new LinkedHashMap<>();
        for (Transaction t : sourceTxs) {
            if (t.getType() == TransactionType.EXPENSE && t.getMerchant() != null && !t.getMerchant().isBlank()) {
                byMerchant.computeIfAbsent(t.getMerchant().trim(), k -> new ArrayList<>()).add(t);
            }
        }
        List<ReportDtos.MerchantSummary> topMerchants = byMerchant.entrySet().stream()
            .map(e -> {
                BigDecimal sum = e.getValue().stream().map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal avg = sum.divide(BigDecimal.valueOf(e.getValue().size()), 2, RoundingMode.HALF_UP);
                return new ReportDtos.MerchantSummary(e.getKey(), e.getValue().size(), sum, avg);
            })
            .sorted(Comparator.comparing(ReportDtos.MerchantSummary::totalAmount).reversed())
            .limit(10)
            .toList();

        List<ReportDtos.ReportSection> sections = List.of(
            new ReportDtos.ReportSection("overview", "Executive Summary & Key Insights", insights, List.of(), List.of()),
            new ReportDtos.ReportSection("visuals", "Interactive Visual Breakdown", List.of(), charts, List.of()),
            new ReportDtos.ReportSection("tables", "Detailed Tables & Ledgers", List.of(), List.of(), tables),
            new ReportDtos.ReportSection("recommendations", "Observations & Recommendations", observations, List.of(), List.of())
        );

        return new ReportDtos.ReportResponse(
            metadata, kpis, insights, sections, charts, tables, observations, topTxs, topMerchants
        );
    }

    private List<String> buildStatementInsights(
        BigDecimal income, BigDecimal expense, BigDecimal prevExpense, double savingsRate,
        List<ReportDtos.ChartPoint> catPoints, String curr
    ) {
        List<String> list = new ArrayList<>();
        Double expDelta = deltaPct(expense, prevExpense);
        if (expDelta != null) {
            list.add(String.format("Total spending %s by %.1f%% compared to the previous month.",
                expDelta >= 0 ? "rose" : "dropped", Math.abs(expDelta)));
        }
        if (!catPoints.isEmpty()) {
            list.add("Highest spending category was " + catPoints.get(0).label() + " (" + fmt(catPoints.get(0).value(), curr) + ").");
        }
        list.add("Net savings rate settled at " + savingsRate + "% on " + fmt(income, curr) + " verified income.");
        return list;
    }

    private ReportDtos.KpiCard kpi(String id, String label, BigDecimal val, String curr, Double delta, boolean upIsGood, String subtitle) {
        String dir = delta == null || delta == 0 ? "FLAT" : (delta > 0 ? "UP" : "DOWN");
        boolean fav = delta == null || (upIsGood ? delta >= 0 : delta <= 0);
        return new ReportDtos.KpiCard(id, label, val, fmt(val, curr), delta, dir, fav, subtitle);
    }

    private ReportDtos.ChartPoint pt(String label, BigDecimal val, BigDecimal sec, BigDecimal tgt, String color, String catId, String drill) {
        return new ReportDtos.ChartPoint(label, val, sec, tgt, color, catId, drill);
    }

    private String fmt(BigDecimal val, String curr) {
        BigDecimal safe = val != null ? val.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        return curr + " " + safe;
    }

    private String formatDeltaString(Double d) {
        if (d == null) return "N/A";
        return (d >= 0 ? "+" : "") + d + "%";
    }

    public static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) return "MONTHLY_STATEMENT";
        return raw.trim().toUpperCase().replace("-", "_");
    }

    private String buildCacheKey(UUID userId, String type, LocalDate start, LocalDate end, ReportDtos.ReportFilterRequest req) {
        return userId + "|" + type + "|" + start + "|" + end + "|" + req.categoryId() + "|" + req.comparePrevious();
    }
}
