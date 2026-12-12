package com.fintrack.service;

import com.fintrack.domain.entity.Account;
import com.fintrack.domain.entity.Category;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.AccountType;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeds default categories and starter wallet for newly registered users.
 */
@Service
@RequiredArgsConstructor
public class DefaultDataService {

    private record CategorySeed(String name, CategoryType type, String icon, String color) {}

    private static final List<CategorySeed> DEFAULT_CATEGORIES = List.of(
        new CategorySeed("Food & Dining", CategoryType.EXPENSE, "utensils", "#F97316"),
        new CategorySeed("Groceries", CategoryType.EXPENSE, "shopping-cart", "#84CC16"),
        new CategorySeed("Transport", CategoryType.EXPENSE, "car", "#06B6D4"),
        new CategorySeed("Housing & Rent", CategoryType.EXPENSE, "home", "#8B5CF6"),
        new CategorySeed("Utilities & Bills", CategoryType.EXPENSE, "zap", "#EAB308"),
        new CategorySeed("Shopping", CategoryType.EXPENSE, "shopping-bag", "#EC4899"),
        new CategorySeed("Entertainment", CategoryType.EXPENSE, "film", "#6366F1"),
        new CategorySeed("Healthcare", CategoryType.EXPENSE, "heart-pulse", "#EF4444"),
        new CategorySeed("Travel", CategoryType.EXPENSE, "plane", "#14B8A6"),
        new CategorySeed("Subscriptions", CategoryType.EXPENSE, "repeat", "#A855F7"),
        new CategorySeed("Education", CategoryType.EXPENSE, "book-open", "#3B82F6"),
        new CategorySeed("Other Expense", CategoryType.EXPENSE, "circle-ellipsis", "#64748B"),
        new CategorySeed("Salary", CategoryType.INCOME, "briefcase", "#10B981"),
        new CategorySeed("Freelance", CategoryType.INCOME, "laptop", "#0EA5E9"),
        new CategorySeed("Investments", CategoryType.INCOME, "trending-up", "#22C55E"),
        new CategorySeed("Gifts & Refunds", CategoryType.INCOME, "gift", "#F59E0B"),
        new CategorySeed("Other Income", CategoryType.INCOME, "plus-circle", "#64748B")
    );

    private final CategoryRepository categoryRepository;
    private final AccountRepository accountRepository;

    @Transactional
    public void seedDefaultsForUser(User user) {
        if (categoryRepository.findByUserIdOrderByTypeAscNameAsc(user.getId()).isEmpty()) {
            List<Category> categories = DEFAULT_CATEGORIES.stream()
                .map(seed -> Category.builder()
                    .user(user)
                    .name(seed.name())
                    .type(seed.type())
                    .icon(seed.icon())
                    .color(seed.color())
                    .isDefault(true)
                    .build())
                .toList();
            categoryRepository.saveAll(categories);
        }

        if (accountRepository.findByUserIdOrderByCreatedAtAsc(user.getId()).isEmpty()) {
            Account cashAccount = Account.builder()
                .user(user)
                .name("Cash Wallet")
                .type(AccountType.CASH)
                .balance(BigDecimal.ZERO)
                .currency(user.getDefaultCurrency())
                .color("#10B981")
                .icon("banknote")
                .isDefault(true)
                .build();
            Account bankAccount = Account.builder()
                .user(user)
                .name("Primary Bank")
                .type(AccountType.BANK)
                .balance(BigDecimal.ZERO)
                .currency(user.getDefaultCurrency())
                .color("#6366F1")
                .icon("landmark")
                .isDefault(false)
                .build();
            accountRepository.saveAll(List.of(cashAccount, bankAccount));
        }
    }
}
