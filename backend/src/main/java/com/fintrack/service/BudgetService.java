package com.fintrack.service;

import com.fintrack.domain.entity.Budget;
import com.fintrack.domain.entity.Category;
import com.fintrack.domain.entity.Notification;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.dto.budget.BudgetRequest;
import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.event.TransactionChangedEvent;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.BudgetRepository;
import com.fintrack.repository.NotificationRepository;
import com.fintrack.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Manages monthly overall and category budgets, progress tracking, and 80%/100% threshold alerts.
 */
@Service
@RequiredArgsConstructor
public class BudgetService {

    private final BudgetRepository budgetRepository;
    private final TransactionRepository transactionRepository;
    private final NotificationRepository notificationRepository;
    private final CategoryService categoryService;
    private final UserService userService;
    private final MailNotificationService mailNotificationService;

    @Transactional(readOnly = true)
    public List<BudgetResponse> listByPeriod(UUID userId, int month, int year) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        return budgetRepository.findByUserIdAndMonthAndYearOrderByCreatedAtAsc(userId, month, year)
            .stream()
            .map(b -> toResponse(b, userId, start, end))
            .toList();
    }

    @Transactional
    public BudgetResponse upsert(UUID userId, BudgetRequest request) {
        User user = userService.getUserOrThrow(userId);
        Category category = null;
        if (request.categoryId() != null) {
            category = categoryService.getOwnedCategoryOrThrow(userId, request.categoryId());
            if (category.getType() != CategoryType.EXPENSE) {
                throw new BadRequestException("Budgets can only be set on expense categories");
            }
        }

        Budget budget = (category == null
            ? budgetRepository.findByUserIdAndCategoryIsNullAndMonthAndYear(userId, request.month(), request.year())
            : budgetRepository.findByUserIdAndCategoryIdAndMonthAndYear(userId, category.getId(), request.month(), request.year()))
            .orElseGet(() -> Budget.builder()
                .user(user)
                .month(request.month())
                .year(request.year())
                .build());

        budget.setCategory(category);
        budget.setAmountLimit(request.amountLimit());

        YearMonth ym = YearMonth.of(request.year(), request.month());
        BigDecimal spent = transactionRepository.sumExpensesByPeriodAndCategory(
            userId, ym.atDay(1), ym.atEndOfMonth(), category != null ? category.getId() : null
        );
        double pct = calculateUtilization(spent, request.amountLimit());
        if (pct < 80.0) {
            budget.setAlert80Sent(false);
        }
        if (pct < 100.0) {
            budget.setAlert100Sent(false);
        }

        Budget saved = budgetRepository.save(budget);
        evaluateSingleBudgetAlert(saved, spent, pct);
        return toResponse(saved, spent, pct);
    }

    @Transactional
    public BudgetResponse update(UUID userId, UUID id, BudgetRequest request) {
        Budget budget = budgetRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Budget not found"));

        Category category = null;
        if (request.categoryId() != null) {
            category = categoryService.getOwnedCategoryOrThrow(userId, request.categoryId());
            if (category.getType() != CategoryType.EXPENSE) {
                throw new BadRequestException("Budgets can only be set on expense categories");
            }
        }

        budget.setCategory(category);
        budget.setMonth(request.month());
        budget.setYear(request.year());
        budget.setAmountLimit(request.amountLimit());

        YearMonth ym = YearMonth.of(request.year(), request.month());
        BigDecimal spent = transactionRepository.sumExpensesByPeriodAndCategory(
            userId, ym.atDay(1), ym.atEndOfMonth(), category != null ? category.getId() : null
        );
        double pct = calculateUtilization(spent, request.amountLimit());
        if (pct < 80.0) {
            budget.setAlert80Sent(false);
        }
        if (pct < 100.0) {
            budget.setAlert100Sent(false);
        }

        Budget saved = budgetRepository.save(budget);
        evaluateSingleBudgetAlert(saved, spent, pct);
        return toResponse(saved, spent, pct);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Budget budget = budgetRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Budget not found"));
        budgetRepository.delete(budget);
    }

    @EventListener
    @Transactional
    public void onTransactionChanged(TransactionChangedEvent event) {
        LocalDate date = event.transactionDate();
        int month = date.getMonthValue();
        int year = date.getYear();
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<Budget> budgets = budgetRepository.findByUserIdAndMonthAndYearOrderByCreatedAtAsc(
            event.userId(), month, year
        );
        for (Budget budget : budgets) {
            UUID catId = budget.getCategory() != null ? budget.getCategory().getId() : null;
            BigDecimal spent = transactionRepository.sumExpensesByPeriodAndCategory(event.userId(), start, end, catId);
            double pct = calculateUtilization(spent, budget.getAmountLimit());
            evaluateSingleBudgetAlert(budget, spent, pct);
        }
    }

    private void evaluateSingleBudgetAlert(Budget budget, BigDecimal spent, double pct) {
        String label = budget.getCategory() != null ? budget.getCategory().getName() : "Overall Monthly Budget";
        User user = budget.getUser();

        if (pct >= 100.0 && !budget.isAlert100Sent()) {
            budget.setAlert100Sent(true);
            budget.setAlert80Sent(true);
            budgetRepository.save(budget);

            String title = "Budget Exceeded: " + label;
            String msg = String.format(
                "You have spent %s %s against your %s %s limit (%.0f%%).",
                spent, user.getDefaultCurrency(), budget.getAmountLimit(), user.getDefaultCurrency(), pct
            );
            createBudgetNotification(user, NotificationType.BUDGET_100, title, msg, budget.getId());
            mailNotificationService.sendEmail(user.getEmail(), "FinTrack Alert: " + title, msg);
        } else if (pct >= 80.0 && !budget.isAlert80Sent()) {
            budget.setAlert80Sent(true);
            budgetRepository.save(budget);

            String title = "80% Budget Reached: " + label;
            String msg = String.format(
                "You have used %.0f%% (%s of %s %s) of your %s budget.",
                pct, spent, budget.getAmountLimit(), user.getDefaultCurrency(), label
            );
            createBudgetNotification(user, NotificationType.BUDGET_80, title, msg, budget.getId());
            mailNotificationService.sendEmail(user.getEmail(), "FinTrack Alert: " + title, msg);
        }
    }

    private void createBudgetNotification(User user, NotificationType type, String title, String message, UUID refId) {
        notificationRepository.save(Notification.builder()
            .user(user)
            .type(type)
            .title(title)
            .message(message)
            .referenceId(refId)
            .build());
    }

    private BudgetResponse toResponse(Budget budget, UUID userId, LocalDate start, LocalDate end) {
        UUID catId = budget.getCategory() != null ? budget.getCategory().getId() : null;
        BigDecimal spent = transactionRepository.sumExpensesByPeriodAndCategory(userId, start, end, catId);
        double pct = calculateUtilization(spent, budget.getAmountLimit());
        return toResponse(budget, spent, pct);
    }

    private BudgetResponse toResponse(Budget budget, BigDecimal spent, double pct) {
        Category cat = budget.getCategory();
        BigDecimal remaining = budget.getAmountLimit().subtract(spent);
        String status = pct >= 100.0 ? "EXCEEDED" : (pct >= 80.0 ? "WARNING" : "ON_TRACK");
        return new BudgetResponse(
            budget.getId(),
            cat != null ? cat.getId() : null,
            cat != null ? cat.getName() : "Overall Monthly Budget",
            cat != null ? cat.getIcon() : "gauge",
            cat != null ? cat.getColor() : "#6366F1",
            cat == null,
            budget.getMonth(),
            budget.getYear(),
            budget.getAmountLimit(),
            spent,
            remaining,
            Math.round(pct * 10.0) / 10.0,
            status,
            budget.isAlert80Sent(),
            budget.isAlert100Sent()
        );
    }

    private double calculateUtilization(BigDecimal spent, BigDecimal limit) {
        if (limit == null || limit.compareTo(BigDecimal.ZERO) <= 0) {
            return 0.0;
        }
        return spent.multiply(BigDecimal.valueOf(100))
            .divide(limit, 2, RoundingMode.HALF_UP)
            .doubleValue();
    }
}
