package com.fintrack.service.fixtures;

import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.*;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.repository.*;
import com.fintrack.service.CurrencyService;
import com.fintrack.service.NotificationService;
import com.fintrack.service.SplitService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Generates realistic multi-month financial data exclusively for isolated temporary guest sessions
 * and dev-profile fixtures (never exposed as a public seeding API).
 */
@Service
@RequiredArgsConstructor
public class GuestFixtureService {

    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final BudgetRepository budgetRepository;
    private final RecurringRuleRepository recurringRuleRepository;
    private final GoalRepository goalRepository;
    private final CategorizationRuleRepository categorizationRuleRepository;
    private final SplitService splitService;
    private final CurrencyService currencyService;
    private final NotificationService notificationService;

    @Transactional
    public void populateGuestWorkspace(User user) {
        String curr = user.getDefaultCurrency();
        BigDecimal scale = currencyService.convert(BigDecimal.ONE, "USD", curr);

        Account bank = accountRepository.save(Account.builder()
            .user(user).name("Checking Account").type(AccountType.BANK)
            .balance(BigDecimal.ZERO).currency(curr).color("#4F46E5").icon("landmark").isDefault(true).build());

        Account card = accountRepository.save(Account.builder()
            .user(user).name("Rewards Credit Card").type(AccountType.CARD)
            .balance(BigDecimal.ZERO).currency(curr).color("#EC4899").icon("credit-card").build());

        Account wallet = accountRepository.save(Account.builder()
            .user(user).name("Digital Wallet / UPI").type(AccountType.UPI)
            .balance(BigDecimal.ZERO).currency(curr).color("#10B981").icon("smartphone").build());

        Map<String, Category> cats = categoryRepository.findByUserIdOrderByTypeAscNameAsc(user.getId()).stream()
            .collect(java.util.stream.Collectors.toMap(Category::getName, c -> c, (a, b) -> a));

        LocalDate today = LocalDate.now();
        for (int m = 2; m >= 0; m--) {
            LocalDate base = today.minusMonths(m);
            int maxDay = m == 0 ? Math.max(2, today.getDayOfMonth()) : 26;

            addTx(user, bank, cats.get("Salary"), TransactionType.INCOME, amt(5200, scale), curr,
                PaymentMethod.BANK_TRANSFER, base.withDayOfMonth(1), "Northstar Systems", "Monthly salary credit", "income,salary");

            if (m == 1) {
                addTx(user, bank, cats.get("Freelance"), TransactionType.INCOME, amt(850, scale), curr,
                    PaymentMethod.BANK_TRANSFER, base.withDayOfMonth(14), "Consulting Retainer", "Design consulting invoice", "freelance");
            }

            addTx(user, bank, cats.get("Housing & Rent"), TransactionType.EXPENSE, amt(1650, scale), curr,
                PaymentMethod.BANK_TRANSFER, base.withDayOfMonth(Math.min(3, maxDay)), "Skyline Apartments", "Monthly rent", "rent,housing");

            addTx(user, card, cats.get("Groceries"), TransactionType.EXPENSE, amt(210 + m * 15, scale), curr,
                PaymentMethod.CARD, base.withDayOfMonth(Math.min(6, maxDay)), "FreshMart", "Weekly groceries", "groceries");

            addTx(user, wallet, cats.get("Food & Dining"), TransactionType.EXPENSE, amt(85 + (m == 0 ? 40 : 0), scale), curr,
                PaymentMethod.UPI, base.withDayOfMonth(Math.min(9, maxDay)), "Bistro Corner", "Dinner with friends", "dining");

            addTx(user, wallet, cats.get("Transport"), TransactionType.EXPENSE, amt(58, scale), curr,
                PaymentMethod.UPI, base.withDayOfMonth(Math.min(12, maxDay)), "Metro Transit", "Monthly pass & rides", "commute");

            addTx(user, card, cats.get("Subscriptions"), TransactionType.EXPENSE, amt(29, scale), curr,
                PaymentMethod.CARD, base.withDayOfMonth(Math.min(15, maxDay)), "Cloud & Streaming", "Monthly subscriptions", "subscriptions");

            addTx(user, bank, cats.get("Utilities & Bills"), TransactionType.EXPENSE, amt(118, scale), curr,
                PaymentMethod.BANK_TRANSFER, base.withDayOfMonth(Math.min(18, maxDay)), "City Power & Fiber", "Electricity and internet", "bills");
        }

        // Budgets for current month
        int month = today.getMonthValue();
        int year = today.getYear();
        budgetRepository.save(Budget.builder()
            .user(user).category(null).month(month).year(year).amountLimit(amt(3400, scale)).build());
        if (cats.containsKey("Food & Dining")) {
            budgetRepository.save(Budget.builder()
                .user(user).category(cats.get("Food & Dining")).month(month).year(year).amountLimit(amt(450, scale)).build());
        }
        if (cats.containsKey("Groceries")) {
            budgetRepository.save(Budget.builder()
                .user(user).category(cats.get("Groceries")).month(month).year(year).amountLimit(amt(520, scale)).build());
        }

        // Recurring bill & savings goal
        recurringRuleRepository.save(RecurringRule.builder()
            .user(user).account(bank).category(cats.get("Housing & Rent"))
            .title("Apartment Rent").type(TransactionType.EXPENSE).amount(amt(1650, scale))
            .currency(curr).paymentMethod(PaymentMethod.BANK_TRANSFER).frequency(RecurrenceFrequency.MONTHLY)
            .nextDueDate(today.plusDays(5)).active(true).autoCreate(true).notes("Monthly lease").build());

        goalRepository.save(Goal.builder()
            .user(user).name("Emergency Fund").targetAmount(amt(15000, scale)).currentAmount(amt(8200, scale))
            .currency(curr).targetDate(today.plusMonths(9)).categoryLabel("Safety").color("#10B981").icon("shield")
            .autoAllocatePercent(new BigDecimal("10.00")).emergencyFund(true).build());

        goalRepository.save(Goal.builder()
            .user(user).name("Travel Reserve").targetAmount(amt(3500, scale)).currentAmount(amt(1600, scale))
            .currency(curr).targetDate(today.plusMonths(5)).categoryLabel("Travel").color("#6366F1").icon("plane").build());

        // Auto-categorization rule & shared group
        if (cats.containsKey("Transport")) {
            categorizationRuleRepository.save(CategorizationRule.builder()
                .user(user).keyword("metro").category(cats.get("Transport")).build());
        }

        var group = splitService.createGroup(user.getId(), new SplitDtos.CreateGroupRequest(
            "Apartment Shared Bills", "Monthly internet and utilities", curr, List.of("Alex", "Sam")));
        splitService.addExpense(user.getId(), group.id(), new SplitDtos.CreateExpenseRequest(
            "High-Speed Fiber", amt(90, scale), "You", today.minusDays(2), "EQUAL", null, null));

        notificationService.notify(
            user,
            NotificationType.SYSTEM,
            "Welcome to FinTrack",
            "You're using a guest session. Create an account to save your data permanently.",
            null
        );
    }

    private void addTx(
        User user, Account account, Category cat, TransactionType type, BigDecimal amount, String currency,
        PaymentMethod method, LocalDate date, String merchant, String notes, String tags
    ) {
        BigDecimal converted = currencyService.convert(amount, currency, user.getDefaultCurrency());
        transactionRepository.save(Transaction.builder()
            .user(user).account(account).category(cat).type(type)
            .amount(amount).currency(currency).convertedAmount(converted)
            .paymentMethod(method).transactionDate(date).merchant(merchant).notes(notes).tags(tags).build());

        BigDecimal acctDelta = currencyService.convert(amount, currency, account.getCurrency());
        account.setBalance(type == TransactionType.INCOME
            ? account.getBalance().add(acctDelta)
            : account.getBalance().subtract(acctDelta));
        accountRepository.save(account);
    }

    private BigDecimal amt(double baseUsd, BigDecimal scale) {
        return BigDecimal.valueOf(baseUsd).multiply(scale).setScale(2, RoundingMode.HALF_UP);
    }
}
