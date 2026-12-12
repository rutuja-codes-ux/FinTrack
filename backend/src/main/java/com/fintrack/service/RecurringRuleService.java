package com.fintrack.service;

import com.fintrack.domain.entity.Account;
import com.fintrack.domain.entity.Category;
import com.fintrack.domain.entity.RecurringRule;
import com.fintrack.domain.entity.Transaction;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.recurring.RecurringRuleRequest;
import com.fintrack.dto.recurring.RecurringRuleResponse;
import com.fintrack.event.TransactionChangedEvent;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.RecurringRuleRepository;
import com.fintrack.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Manages recurring transaction rules (rent, subscriptions, SIPs) and scheduled execution.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecurringRuleService {

    private final RecurringRuleRepository recurringRuleRepository;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<RecurringRuleResponse> list(UUID userId) {
        return recurringRuleRepository.findByUserIdOrderByNextDueDateAsc(userId)
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<RecurringRuleResponse> listUpcoming(UUID userId, int days) {
        LocalDate today = LocalDate.now();
        return recurringRuleRepository
            .findByUserIdAndActiveTrueAndNextDueDateBetweenOrderByNextDueDateAsc(userId, today, today.plusDays(days))
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public RecurringRuleResponse create(UUID userId, RecurringRuleRequest request) {
        if (request.type() == TransactionType.TRANSFER) {
            throw new BadRequestException("Recurring rules support EXPENSE or INCOME types");
        }
        User user = userService.getUserOrThrow(userId);
        Account account = accountService.getOwnedAccountOrThrow(userId, request.accountId());
        Category category = request.categoryId() != null
            ? categoryService.getOwnedCategoryOrThrow(userId, request.categoryId())
            : null;

        RecurringRule rule = RecurringRule.builder()
            .user(user)
            .account(account)
            .category(category)
            .title(request.title().trim())
            .type(request.type())
            .amount(request.amount())
            .currency(request.currency() != null ? request.currency().toUpperCase() : account.getCurrency())
            .paymentMethod(request.paymentMethod())
            .frequency(request.frequency())
            .nextDueDate(request.nextDueDate())
            .endDate(request.endDate())
            .active(request.active() != null ? request.active() : true)
            .autoCreate(request.autoCreate() != null ? request.autoCreate() : true)
            .notes(request.notes())
            .build();

        return toResponse(recurringRuleRepository.save(rule));
    }

    @Transactional
    public RecurringRuleResponse update(UUID userId, UUID id, RecurringRuleRequest request) {
        RecurringRule rule = recurringRuleRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Recurring rule not found"));

        Account account = accountService.getOwnedAccountOrThrow(userId, request.accountId());
        Category category = request.categoryId() != null
            ? categoryService.getOwnedCategoryOrThrow(userId, request.categoryId())
            : null;

        rule.setAccount(account);
        rule.setCategory(category);
        rule.setTitle(request.title().trim());
        rule.setType(request.type());
        rule.setAmount(request.amount());
        if (request.currency() != null) {
            rule.setCurrency(request.currency().toUpperCase());
        }
        rule.setPaymentMethod(request.paymentMethod());
        rule.setFrequency(request.frequency());
        rule.setNextDueDate(request.nextDueDate());
        rule.setEndDate(request.endDate());
        if (request.active() != null) rule.setActive(request.active());
        if (request.autoCreate() != null) rule.setAutoCreate(request.autoCreate());
        rule.setNotes(request.notes());

        return toResponse(recurringRuleRepository.save(rule));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        RecurringRule rule = recurringRuleRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Recurring rule not found"));
        recurringRuleRepository.delete(rule);
    }

    @Scheduled(cron = "0 5 0 * * *")
    @Transactional
    public void scheduledProcessDueRules() {
        int processed = processDueRulesForUser(null);
        if (processed > 0) {
            log.info("Processed {} due recurring transaction rules", processed);
        }
    }

    @Transactional
    public int processDueRulesForUser(UUID userIdFilter) {
        LocalDate today = LocalDate.now();
        List<RecurringRule> dueRules = recurringRuleRepository.findByActiveTrueAndNextDueDateLessThanEqual(today);
        int executed = 0;

        for (RecurringRule rule : dueRules) {
            if (userIdFilter != null && !rule.getUser().getId().equals(userIdFilter)) {
                continue;
            }
            if (rule.getEndDate() != null && rule.getNextDueDate().isAfter(rule.getEndDate())) {
                rule.setActive(false);
                recurringRuleRepository.save(rule);
                continue;
            }

            User user = rule.getUser();
            if (rule.isAutoCreate()) {
                Account acc = rule.getAccount();
                BigDecimal deltaInAccount = currencyService.convert(rule.getAmount(), rule.getCurrency(), acc.getCurrency());
                BigDecimal convertedDefault = currencyService.convert(rule.getAmount(), rule.getCurrency(), user.getDefaultCurrency());

                if (rule.getType() == TransactionType.EXPENSE) {
                    acc.setBalance(acc.getBalance().subtract(deltaInAccount));
                } else {
                    acc.setBalance(acc.getBalance().add(deltaInAccount));
                }
                accountRepository.save(acc);

                Transaction tx = Transaction.builder()
                    .user(user)
                    .account(acc)
                    .category(rule.getCategory())
                    .type(rule.getType())
                    .amount(rule.getAmount())
                    .currency(rule.getCurrency())
                    .convertedAmount(convertedDefault)
                    .paymentMethod(rule.getPaymentMethod())
                    .transactionDate(rule.getNextDueDate())
                    .merchant(rule.getTitle())
                    .notes(rule.getNotes() != null ? rule.getNotes() : "Auto-created from recurring schedule")
                    .recurringRule(rule)
                    .build();
                transactionRepository.save(tx);
                eventPublisher.publishEvent(new TransactionChangedEvent(user.getId(), tx.getTransactionDate()));
            }

            notificationService.notify(
                user,
                NotificationType.RECURRING_DUE,
                (rule.isAutoCreate() ? "Recurring Processed: " : "Recurring Due: ") + rule.getTitle(),
                String.format("%s (%s %s) for %s", rule.getTitle(), rule.getAmount(), rule.getCurrency(), rule.getNextDueDate()),
                rule.getId()
            );

            rule.setLastExecutedDate(rule.getNextDueDate());
            LocalDate nextDate = advanceDate(rule.getNextDueDate(), rule.getFrequency());
            rule.setNextDueDate(nextDate);
            if (rule.getEndDate() != null && nextDate.isAfter(rule.getEndDate())) {
                rule.setActive(false);
            }
            recurringRuleRepository.save(rule);
            executed++;
        }
        return executed;
    }

    private LocalDate advanceDate(LocalDate date, RecurrenceFrequency frequency) {
        return switch (frequency) {
            case DAILY -> date.plusDays(1);
            case WEEKLY -> date.plusWeeks(1);
            case MONTHLY -> date.plusMonths(1);
            case YEARLY -> date.plusYears(1);
        };
    }

    private RecurringRuleResponse toResponse(RecurringRule r) {
        return new RecurringRuleResponse(
            r.getId(),
            r.getAccount().getId(),
            r.getAccount().getName(),
            r.getCategory() != null ? r.getCategory().getId() : null,
            r.getCategory() != null ? r.getCategory().getName() : null,
            r.getCategory() != null ? r.getCategory().getColor() : "#6366F1",
            r.getTitle(),
            r.getType(),
            r.getAmount(),
            r.getCurrency(),
            r.getPaymentMethod(),
            r.getFrequency(),
            r.getNextDueDate(),
            r.getEndDate(),
            r.getLastExecutedDate(),
            r.isActive(),
            r.isAutoCreate(),
            r.getNotes()
        );
    }
}
