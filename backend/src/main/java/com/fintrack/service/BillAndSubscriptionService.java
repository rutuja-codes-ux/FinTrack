package com.fintrack.service;

import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.event.TransactionChangedEvent;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Handles Bills Calendar (3d/1d reminders & mark-as-paid) and Subscription Detection.
 */
@Service
@RequiredArgsConstructor
public class BillAndSubscriptionService {

    private final RecurringRuleRepository recurringRuleRepository;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final NotificationService notificationService;
    private final MailNotificationService mailNotificationService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<Phase4Dtos.BillResponse> listBills(UUID userId) {
        LocalDate today = LocalDate.now();
        return recurringRuleRepository.findByUserIdOrderByNextDueDateAsc(userId).stream()
            .filter(r -> r.getType() == TransactionType.EXPENSE && !"CANCELLED".equalsIgnoreCase(r.getStatus()))
            .map(r -> {
                long days = ChronoUnit.DAYS.between(today, r.getNextDueDate());
                String dueStatus = !r.isActive()
                    ? "PAUSED"
                    : (days < 0 ? "OVERDUE" : (days <= 3 ? "DUE_SOON" : "UPCOMING"));
                return new Phase4Dtos.BillResponse(
                    r.getId(),
                    r.getTitle(),
                    r.getAmount(),
                    r.getCurrency(),
                    r.getFrequency(),
                    r.getNextDueDate(),
                    r.getLastExecutedDate(),
                    days,
                    dueStatus,
                    r.getAccount().getId(),
                    r.getAccount().getName(),
                    r.getCategory() != null ? r.getCategory().getName() : "Bills",
                    r.getCategory() != null ? r.getCategory().getColor() : "#F59E0B",
                    r.isActive()
                );
            })
            .toList();
    }

    @Transactional
    public Phase4Dtos.BillResponse createBill(UUID userId, Phase4Dtos.BillRequest req) {
        User user = userService.getUserOrThrow(userId);
        Account acc = accountService.getOwnedAccountOrThrow(userId, req.accountId());
        Category cat = req.categoryId() != null ? categoryService.getOwnedCategoryOrThrow(userId, req.categoryId()) : null;

        RecurringRule rule = recurringRuleRepository.save(RecurringRule.builder()
            .user(user)
            .account(acc)
            .category(cat)
            .title(req.title().trim())
            .type(TransactionType.EXPENSE)
            .amount(req.amount())
            .currency(req.currency() != null ? req.currency().toUpperCase() : acc.getCurrency())
            .paymentMethod(PaymentMethod.BANK_TRANSFER)
            .frequency(req.frequency())
            .nextDueDate(req.nextDueDate())
            .active(true)
            .autoCreate(false)
            .bill(true)
            .status("ACTIVE")
            .notes(req.notes())
            .build());

        return listBills(userId).stream().filter(b -> b.id().equals(rule.getId())).findFirst().orElseThrow();
    }

    @Transactional
    public Phase4Dtos.BillResponse markPaid(UUID userId, UUID billId) {
        RecurringRule rule = recurringRuleRepository.findByIdAndUserId(billId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Bill not found"));
        User user = rule.getUser();
        Account acc = rule.getAccount();

        BigDecimal debitAcc = currencyService.convert(rule.getAmount(), rule.getCurrency(), acc.getCurrency());
        BigDecimal convertedDefault = currencyService.convert(rule.getAmount(), rule.getCurrency(), user.getDefaultCurrency());
        acc.setBalance(acc.getBalance().subtract(debitAcc));
        accountRepository.save(acc);

        LocalDate paidDate = LocalDate.now();
        Transaction tx = transactionRepository.save(Transaction.builder()
            .user(user)
            .account(acc)
            .category(rule.getCategory())
            .type(TransactionType.EXPENSE)
            .amount(rule.getAmount())
            .currency(rule.getCurrency())
            .convertedAmount(convertedDefault)
            .paymentMethod(rule.getPaymentMethod())
            .transactionDate(paidDate)
            .merchant(rule.getTitle())
            .notes("Bill marked paid")
            .recurringRule(rule)
            .build());
        eventPublisher.publishEvent(new TransactionChangedEvent(userId, tx.getTransactionDate()));

        rule.setLastExecutedDate(paidDate);
        rule.setNextDueDate(advanceDate(rule.getNextDueDate(), rule.getFrequency()));
        recurringRuleRepository.save(rule);

        return listBills(userId).stream().filter(b -> b.id().equals(rule.getId())).findFirst().orElseThrow();
    }

    @Scheduled(cron = "0 15 0 * * *")
    @Transactional
    public void scheduledBillReminders() {
        sendDueRemindersForUser(null);
    }

    @Transactional
    public int sendDueRemindersForUser(UUID userIdFilter) {
        LocalDate today = LocalDate.now();
        List<RecurringRule> upcoming = recurringRuleRepository.findAll().stream()
            .filter(RecurringRule::isActive)
            .filter(r -> userIdFilter == null || r.getUser().getId().equals(userIdFilter))
            .filter(r -> {
                long days = ChronoUnit.DAYS.between(today, r.getNextDueDate());
                return days == 3 || days == 1 || days == 0;
            })
            .toList();

        for (RecurringRule r : upcoming) {
            long days = ChronoUnit.DAYS.between(today, r.getNextDueDate());
            String when = days == 0 ? "today" : (days == 1 ? "tomorrow" : "in 3 days");
            String title = "Bill Reminder: " + r.getTitle();
            String msg = String.format("%s (%s %s) is due %s (%s).",
                r.getTitle(), r.getAmount(), r.getCurrency(), when, r.getNextDueDate());
            notificationService.notify(r.getUser(), NotificationType.RECURRING_DUE, title, msg, r.getId());
            mailNotificationService.sendEmail(r.getUser().getEmail(), "FinTrack " + title, msg);
        }
        return upcoming.size();
    }

    /**
     * Detects active & historical recurring subscriptions, calculates monthly/yearly costs,
     * and flags price hikes or suspected duplicates.
     */
    @Transactional(readOnly = true)
    public Phase4Dtos.SubscriptionSummaryResponse detectSubscriptions(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        String defaultCurrency = user.getDefaultCurrency();

        List<Phase4Dtos.SubscriptionItem> items = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();

        // 1. From explicit recurring rules (non-bill subscriptions or subscription category)
        List<RecurringRule> rules = recurringRuleRepository.findByUserIdOrderByNextDueDateAsc(userId);
        Map<String, Integer> merchantRuleCounts = new HashMap<>();
        for (RecurringRule r : rules) {
            String key = r.getTitle().trim().toLowerCase();
            merchantRuleCounts.merge(key, 1, Integer::sum);
        }

        for (RecurringRule r : rules) {
            boolean isSub = !r.isBill() || (r.getCategory() != null && r.getCategory().getName().toLowerCase().contains("sub"));
            if (!isSub) continue;

            String key = r.getTitle().trim().toLowerCase();
            seenKeys.add(key);

            BigDecimal monthly = toMonthlyCost(currencyService.convert(r.getAmount(), r.getCurrency(), defaultCurrency), r.getFrequency());
            BigDecimal annual = monthly.multiply(BigDecimal.valueOf(12)).setScale(2, RoundingMode.HALF_UP);

            items.add(new Phase4Dtos.SubscriptionItem(
                r.getId(),
                r.getTitle(),
                monthly,
                annual,
                defaultCurrency,
                r.getFrequency().name(),
                r.getLastExecutedDate(),
                r.getNextDueDate(),
                false,
                null,
                merchantRuleCounts.getOrDefault(key, 1) > 1,
                r.isActive(),
                r.getStatus()
            ));
        }

        // 2. Auto-detect from 12-month transaction history (2+ similar-interval charges by same merchant)
        LocalDate today = LocalDate.now();
        List<Transaction> txs = transactionRepository.findAllActiveInPeriodWithDetails(userId, today.minusMonths(12), today);
        Map<String, List<Transaction>> byMerchant = new LinkedHashMap<>();
        for (Transaction tx : txs) {
            if (tx.getType() != TransactionType.EXPENSE || tx.getMerchant() == null || tx.getMerchant().isBlank()) {
                continue;
            }
            String key = tx.getMerchant().trim().toLowerCase();
            byMerchant.computeIfAbsent(key, k -> new ArrayList<>()).add(tx);
        }

        for (var entry : byMerchant.entrySet()) {
            String key = entry.getKey();
            if (seenKeys.contains(key)) continue;
            List<Transaction> list = entry.getValue();
            if (list.size() < 2) continue;

            list.sort(Comparator.comparing(Transaction::getTransactionDate));
            long span = ChronoUnit.DAYS.between(list.get(list.size() - 2).getTransactionDate(), list.get(list.size() - 1).getTransactionDate());
            boolean isMonthlyLike = span >= 25 && span <= 35;
            boolean isSubCategory = list.stream().anyMatch(t -> t.getCategory() != null && t.getCategory().getName().equalsIgnoreCase("Subscriptions"));
            if (!isMonthlyLike && !isSubCategory) continue;

            Transaction latest = list.get(list.size() - 1);
            Transaction prev = list.get(list.size() - 2);
            boolean priceHiked = prev.getConvertedAmount().compareTo(BigDecimal.ZERO) > 0
                && latest.getConvertedAmount().compareTo(prev.getConvertedAmount().multiply(new BigDecimal("1.05"))) >= 0;

            BigDecimal monthly = latest.getConvertedAmount().setScale(2, RoundingMode.HALF_UP);
            BigDecimal annual = monthly.multiply(BigDecimal.valueOf(12)).setScale(2, RoundingMode.HALF_UP);

            items.add(new Phase4Dtos.SubscriptionItem(
                null,
                latest.getMerchant(),
                monthly,
                annual,
                defaultCurrency,
                "MONTHLY",
                latest.getTransactionDate(),
                latest.getTransactionDate().plusMonths(1),
                priceHiked,
                priceHiked ? prev.getConvertedAmount() : null,
                false,
                true,
                "DETECTED"
            ));
        }

        BigDecimal totalMonthly = items.stream()
            .filter(Phase4Dtos.SubscriptionItem::active)
            .map(Phase4Dtos.SubscriptionItem::monthlyCost)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new Phase4Dtos.SubscriptionSummaryResponse(
            defaultCurrency,
            totalMonthly,
            totalMonthly.multiply(BigDecimal.valueOf(12)).setScale(2, RoundingMode.HALF_UP),
            (int) items.stream().filter(Phase4Dtos.SubscriptionItem::active).count(),
            items
        );
    }

    @Transactional
    public void cancelSubscription(UUID userId, UUID ruleId) {
        RecurringRule rule = recurringRuleRepository.findByIdAndUserId(ruleId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Subscription rule not found"));
        rule.setActive(false);
        rule.setStatus("CANCELLED");
        recurringRuleRepository.save(rule);
        notificationService.notify(
            rule.getUser(),
            NotificationType.SYSTEM,
            "Subscription Cancelled: " + rule.getTitle(),
            "Marked " + rule.getTitle() + " as cancelled. No future charges will be auto-scheduled.",
            rule.getId()
        );
    }

    private BigDecimal toMonthlyCost(BigDecimal amount, RecurrenceFrequency freq) {
        return switch (freq) {
            case DAILY -> amount.multiply(BigDecimal.valueOf(30));
            case WEEKLY -> amount.multiply(BigDecimal.valueOf(4.33)).setScale(2, RoundingMode.HALF_UP);
            case MONTHLY -> amount;
            case YEARLY -> amount.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
        };
    }

    private LocalDate advanceDate(LocalDate date, RecurrenceFrequency freq) {
        return switch (freq) {
            case DAILY -> date.plusDays(1);
            case WEEKLY -> date.plusWeeks(1);
            case MONTHLY -> date.plusMonths(1);
            case YEARLY -> date.plusYears(1);
        };
    }
}
