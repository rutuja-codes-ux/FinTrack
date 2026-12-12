package com.fintrack.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.budget.BudgetRequest;
import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.dto.goal.GoalRequest;
import com.fintrack.dto.goal.GoalResponse;
import com.fintrack.dto.scenario.ScenarioDtos;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Unified Scenario Planner computing real-data simulations across budget cuts, income boosts, and loan prepayments,
 * plus persistence for side-by-side comparison and 1-click conversion into budgets or savings goals.
 */
@Service
@RequiredArgsConstructor
public class ScenarioService {

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final GoalRepository goalRepository;
    private final LoanRepository loanRepository;
    private final SavedScenarioRepository scenarioRepository;
    private final CardAndLoanService cardAndLoanService;
    private final BudgetService budgetService;
    private final GoalService goalService;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public ScenarioDtos.SimulationResult simulate(UUID userId, ScenarioDtos.SimulateRequest req) {
        User user = userService.getUserOrThrow(userId);
        String curr = user.getDefaultCurrency();
        String type = req.scenarioType().trim().toUpperCase();

        LocalDate today = LocalDate.now();
        LocalDate ninetyDaysAgo = today.minusDays(90);
        List<Transaction> history = transactionRepository.findAllActiveInPeriodWithDetails(userId, ninetyDaysAgo, today);

        long historyDays = history.isEmpty() ? 0 : ChronoUnit.DAYS.between(
            history.stream().map(Transaction::getTransactionDate).min(LocalDate::compareTo).orElse(today),
            today
        ) + 1;

        if ("LOAN_PREPAY".equals(type)) {
            return simulateLoanPrepay(userId, curr, req, historyDays);
        }

        // Income/expense projections require meaningful baseline history (>= 14 days span or >= 3 transactions)
        boolean enoughHistory = history.size() >= 3 || historyDays >= 14;
        if (!enoughHistory && history.isEmpty()) {
            return new ScenarioDtos.SimulationResult(
                type, curr, true, historyDays,
                "Log at least 2 weeks of transactions to simulate realistic savings and budget projections.",
                true, "Projection unavailable without transaction history.",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, null, null, null,
                "Add at least 1 month of income and expenses to unlock real scenario projections.",
                null, null, null
            );
        }

        double spanMonths = Math.max(1.0, Math.min(3.0, Math.ceil(historyDays / 30.0)));
        BigDecimal totalInc = history.stream().filter(t -> t.getType() == TransactionType.INCOME)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalExp = history.stream().filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal avgMonthlyInc = totalInc.divide(BigDecimal.valueOf(spanMonths), 2, RoundingMode.HALF_UP);
        BigDecimal avgMonthlyExp = totalExp.divide(BigDecimal.valueOf(spanMonths), 2, RoundingMode.HALF_UP);
        BigDecimal baselineSavings = avgMonthlyInc.subtract(avgMonthlyExp);

        BigDecimal extra = req.extraMonthlyAmount() != null ? req.extraMonthlyAmount() : BigDecimal.ZERO;
        BigDecimal cutPct = req.cutPercent() != null ? req.cutPercent() : BigDecimal.ZERO;

        if ("INCOME_BOOST".equals(type)) {
            BigDecimal afterSavings = baselineSavings.add(extra);
            Goal targetGoal = resolveGoal(userId, req.goalId());
            EtaComparison eta = computeGoalEta(targetGoal, baselineSavings, afterSavings);
            String msg = String.format(
                "Adding %s %s/month in extra income raises monthly savings from %s %s to %s %s%s.",
                curr, extra.setScale(0, RoundingMode.HALF_UP),
                curr, baselineSavings, curr, afterSavings,
                targetGoal != null && eta.monthsSaved > 0
                    ? " and reaches " + targetGoal.getName() + " " + eta.monthsSaved + " month(s) sooner"
                    : ""
            );
            return new ScenarioDtos.SimulationResult(
                type, curr, !enoughHistory, historyDays,
                enoughHistory ? null : "Limited history detected (< 14 days). Add more entries to refine this projection.",
                true,
                "Projection · Based on your last " + (int) spanMonths + " month(s) of verified cash flow.",
                baselineSavings, afterSavings, extra, extra.multiply(BigDecimal.valueOf(12)),
                eta.beforeMonths, eta.afterMonths, eta.monthsSaved, null,
                msg, null, null, targetGoal != null ? targetGoal.getId() : null
            );
        }

        // Default: BUDGET_CUT
        Category category = req.categoryId() != null
            ? categoryRepository.findByIdAndUserId(req.categoryId(), userId).orElse(null)
            : null;
        BigDecimal catMonthlyAvg = category == null
            ? avgMonthlyExp
            : history.stream()
                .filter(t -> t.getType() == TransactionType.EXPENSE && t.getCategory() != null
                    && category.getId().equals(t.getCategory().getId()))
                .map(Transaction::getConvertedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(spanMonths), 2, RoundingMode.HALF_UP);

        BigDecimal monthlyCutSavings = catMonthlyAvg.multiply(cutPct)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal totalImpact = monthlyCutSavings.add(extra);
        BigDecimal suggestedLimit = catMonthlyAvg.subtract(monthlyCutSavings).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal afterSavings = baselineSavings.add(totalImpact);

        Goal targetGoal = resolveGoal(userId, req.goalId());
        EtaComparison eta = computeGoalEta(targetGoal, baselineSavings, afterSavings);
        String label = category != null ? category.getName() : "overall spending";

        String msg = String.format(
            "Cutting %s by %s%% saves %s %s/month%s.",
            label, cutPct.stripTrailingZeros().toPlainString(), curr, totalImpact,
            targetGoal != null && eta.monthsSaved > 0
                ? " and gets you to " + targetGoal.getName() + " " + eta.monthsSaved + " month(s) sooner"
                : ""
        );

        return new ScenarioDtos.SimulationResult(
            "BUDGET_CUT", curr, !enoughHistory, historyDays,
            enoughHistory ? null : "Add at least 2 weeks of transactions for higher projection accuracy.",
            true,
            "Projection · Based on your last " + (int) spanMonths + " month(s) of real " + label + " spending (" + curr + " " + catMonthlyAvg + "/mo avg).",
            catMonthlyAvg, suggestedLimit, totalImpact, totalImpact.multiply(BigDecimal.valueOf(12)),
            eta.beforeMonths, eta.afterMonths, eta.monthsSaved, null,
            msg,
            category != null ? category.getId() : null,
            suggestedLimit,
            targetGoal != null ? targetGoal.getId() : null
        );
    }

    private ScenarioDtos.SimulationResult simulateLoanPrepay(
        UUID userId, String curr, ScenarioDtos.SimulateRequest req, long historyDays
    ) {
        Loan loan = req.loanId() != null
            ? loanRepository.findByIdAndUserId(req.loanId(), userId).orElse(null)
            : loanRepository.findByUserIdOrderByNextDueDateAsc(userId).stream().findFirst().orElse(null);

        if (loan == null) {
            return new ScenarioDtos.SimulationResult(
                "LOAN_PREPAY", curr, true, historyDays,
                "Add an active Loan or EMI in Bills, Cards & Loans to simulate prepayment savings.",
                true, "No active loan available to simulate.",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, null, null, null,
                "No loan found yet. Add a loan to project interest & tenure savings.",
                null, null, null
            );
        }

        BigDecimal extraMonthly = req.extraMonthlyAmount() != null ? req.extraMonthlyAmount() : BigDecimal.ZERO;
        BigDecimal lump = req.lumpSumAmount() != null ? req.lumpSumAmount() : BigDecimal.ZERO;
        Phase4Dtos.PrepaymentSimulationResponse sim = cardAndLoanService.simulatePrepayment(
            userId, loan.getId(), extraMonthly, lump
        );

        String summary = String.format(
            "Paying %s %s extra/month on %s saves %s %s in interest and finishes %d month(s) sooner.",
            loan.getCurrency(), extraMonthly, loan.getName(), loan.getCurrency(), sim.interestSaved(), sim.monthsSaved()
        );

        return new ScenarioDtos.SimulationResult(
            "LOAN_PREPAY", loan.getCurrency(), false, historyDays, null,
            true,
            "Projection · Fixed-rate reducing-balance amortization schedule at " + loan.getAnnualInterestRate() + "% p.a.",
            loan.getEmiAmount(), loan.getEmiAmount().add(extraMonthly),
            extraMonthly, extraMonthly.multiply(BigDecimal.valueOf(12)),
            sim.baseMonthsRemaining(), sim.newMonthsRemaining(), sim.monthsSaved(), sim.interestSaved(),
            summary, null, null, null
        );
    }

    @Transactional(readOnly = true)
    public List<ScenarioDtos.SavedScenarioResponse> listSaved(UUID userId) {
        return scenarioRepository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public ScenarioDtos.SavedScenarioResponse saveScenario(UUID userId, ScenarioDtos.SaveScenarioRequest req) {
        User user = userService.getUserOrThrow(userId);
        ScenarioDtos.SimulationResult res = simulate(userId, req.config());
        SavedScenario saved = scenarioRepository.save(SavedScenario.builder()
            .user(user)
            .name(req.name().trim())
            .scenarioType(res.scenarioType())
            .configJson(writeJson(req.config()))
            .resultJson(writeJson(res))
            .build());
        return toResponse(saved);
    }

    @Transactional
    public void deleteScenario(UUID userId, UUID scenarioId) {
        SavedScenario s = scenarioRepository.findByIdAndUserId(scenarioId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
        scenarioRepository.delete(s);
    }

    @Transactional
    public BudgetResponse applyToBudget(UUID userId, UUID scenarioId) {
        SavedScenario s = scenarioRepository.findByIdAndUserId(scenarioId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
        ScenarioDtos.SimulationResult res = readJson(s.getResultJson(), ScenarioDtos.SimulationResult.class);
        if (res.suggestedCategoryBudgetLimit() == null || res.suggestedCategoryBudgetLimit().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("This scenario does not specify a valid positive budget limit");
        }
        LocalDate now = LocalDate.now();
        return budgetService.upsert(userId, new BudgetRequest(
            res.targetCategoryId(), now.getMonthValue(), now.getYear(), res.suggestedCategoryBudgetLimit()
        ));
    }

    @Transactional
    public GoalResponse createGoalFromScenario(UUID userId, UUID scenarioId) {
        SavedScenario s = scenarioRepository.findByIdAndUserId(scenarioId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
        ScenarioDtos.SimulationResult res = readJson(s.getResultJson(), ScenarioDtos.SimulationResult.class);
        BigDecimal annualTarget = res.annualImpact() != null && res.annualImpact().compareTo(BigDecimal.ZERO) > 0
            ? res.annualImpact()
            : new BigDecimal("12000");

        return goalService.create(userId, new GoalRequest(
            s.getName() + " Savings Target",
            annualTarget,
            BigDecimal.ZERO,
            res.currency(),
            LocalDate.now().plusMonths(12),
            "Scenario Plan",
            "#4F46E5",
            "target",
            BigDecimal.ZERO,
            false
        ));
    }

    // ---- Pure deterministic helpers (guarded against <=0 savings & overflow) ----

    public static EtaComparison computeGoalEta(Goal goal, BigDecimal beforeMonthly, BigDecimal afterMonthly) {
        if (goal == null) return new EtaComparison(null, null, 0);
        BigDecimal remaining = goal.getTargetAmount().subtract(goal.getCurrentAmount()).max(BigDecimal.ZERO);
        if (remaining.compareTo(BigDecimal.ZERO) == 0) return new EtaComparison(0, 0, 0);

        Integer beforeM = beforeMonthly.compareTo(BigDecimal.ZERO) > 0
            ? remaining.divide(beforeMonthly, 0, RoundingMode.CEILING).min(BigDecimal.valueOf(600)).intValue()
            : 120;
        Integer afterM = afterMonthly.compareTo(BigDecimal.ZERO) > 0
            ? remaining.divide(afterMonthly, 0, RoundingMode.CEILING).min(BigDecimal.valueOf(600)).intValue()
            : beforeM;
        int saved = Math.max(0, beforeM - afterM);
        return new EtaComparison(beforeM, afterM, saved);
    }

    public record EtaComparison(Integer beforeMonths, Integer afterMonths, int monthsSaved) {}

    private Goal resolveGoal(UUID userId, UUID goalId) {
        if (goalId != null) {
            return goalRepository.findByIdAndUserId(goalId, userId).orElse(null);
        }
        return goalRepository.findByUserIdOrderByTargetDateAsc(userId).stream().findFirst().orElse(null);
    }

    private ScenarioDtos.SavedScenarioResponse toResponse(SavedScenario s) {
        return new ScenarioDtos.SavedScenarioResponse(
            s.getId(),
            s.getName(),
            s.getScenarioType(),
            readJson(s.getConfigJson(), ScenarioDtos.SimulateRequest.class),
            readJson(s.getResultJson(), ScenarioDtos.SimulationResult.class),
            s.getUpdatedAt()
        );
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private <T> T readJson(String json, Class<T> clazz) {
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
