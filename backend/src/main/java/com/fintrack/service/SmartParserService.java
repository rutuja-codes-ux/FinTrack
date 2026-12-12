package com.fintrack.service;

import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.AccountType;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.smart.SmartDtos;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.CategoryRepository;
import com.fintrack.repository.MerchantCategoryMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based natural-language and India-first UPI/bank SMS parser with persistent merchant-to-category learning
 * and an optional LLM fallback behind a feature flag.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmartParserService {

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
        "(?:(?:rs\\.?|inr|₹|\\$|€|£)\\s*)?([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SMS_AMOUNT_PATTERN = Pattern.compile(
        "(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SMS_DATE_PATTERN = Pattern.compile(
        "(\\d{2}[-/]\\d{2}[-/]\\d{2,4})"
    );
    private static final Pattern PAID_TO_PERSON = Pattern.compile(
        "(?:paid|sent|gave|to)\\s+([A-Z][a-zA-Z]+)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SMS_VPA_OR_MERCHANT = Pattern.compile(
        "(?:to\\s+vpa\\s+[^\\s(]+\\s*\\(([^)]+)\\)|at\\s+([A-Za-z0-9 &._-]{2,40}?)(?:\\s+on|\\s+ref|\\.|,|$)|to\\s+([A-Za-z0-9 &._-]{2,40}?)(?:\\s+on|\\s+ref|\\.|,|$))",
        Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, String> KEYWORD_TO_CATEGORY = Map.ofEntries(
        Map.entry("chai", "Food & Dining"),
        Map.entry("coffee", "Food & Dining"),
        Map.entry("tea", "Food & Dining"),
        Map.entry("dinner", "Food & Dining"),
        Map.entry("lunch", "Food & Dining"),
        Map.entry("breakfast", "Food & Dining"),
        Map.entry("swiggy", "Food & Dining"),
        Map.entry("zomato", "Food & Dining"),
        Map.entry("restaurant", "Food & Dining"),
        Map.entry("grocery", "Groceries"),
        Map.entry("groceries", "Groceries"),
        Map.entry("blinkit", "Groceries"),
        Map.entry("zepto", "Groceries"),
        Map.entry("bigbasket", "Groceries"),
        Map.entry("uber", "Transport"),
        Map.entry("ola", "Transport"),
        Map.entry("metro", "Transport"),
        Map.entry("auto", "Transport"),
        Map.entry("cab", "Transport"),
        Map.entry("petrol", "Transport"),
        Map.entry("fuel", "Transport"),
        Map.entry("rent", "Housing & Rent"),
        Map.entry("electricity", "Utilities & Bills"),
        Map.entry("wifi", "Utilities & Bills"),
        Map.entry("broadband", "Utilities & Bills"),
        Map.entry("recharge", "Utilities & Bills"),
        Map.entry("netflix", "Subscriptions"),
        Map.entry("spotify", "Subscriptions"),
        Map.entry("amazon", "Shopping"),
        Map.entry("flipkart", "Shopping"),
        Map.entry("myntra", "Shopping"),
        Map.entry("pharmacy", "Healthcare"),
        Map.entry("medicine", "Healthcare"),
        Map.entry("doctor", "Healthcare"),
        Map.entry("flight", "Travel"),
        Map.entry("hotel", "Travel"),
        Map.entry("salary", "Salary"),
        Map.entry("bonus", "Salary"),
        Map.entry("freelance", "Freelance"),
        Map.entry("dividend", "Investments")
    );

    private final CategoryRepository categoryRepository;
    private final AccountRepository accountRepository;
    private final MerchantCategoryMappingRepository merchantMappingRepository;
    private final UserService userService;
    private final CategoryService categoryService;

    @Value("${app.nlp.llm-enabled:false}")
    private boolean llmEnabled;

    @Transactional
    public void learnMerchantCategory(UUID userId, String merchantRaw, Category category) {
        if (merchantRaw == null || merchantRaw.isBlank() || category == null) {
            return;
        }
        String key = normalizeMerchantKey(merchantRaw);
        if (key.length() < 2) return;

        User user = userService.getUserOrThrow(userId);
        MerchantCategoryMapping mapping = merchantMappingRepository.findByUserIdAndMerchantKey(userId, key)
            .orElseGet(() -> MerchantCategoryMapping.builder().user(user).merchantKey(key).build());
        mapping.setCategory(category);
        merchantMappingRepository.save(mapping);
    }

    @Transactional(readOnly = true)
    public List<SmartDtos.MerchantMappingResponse> listLearnedMerchants(UUID userId) {
        return merchantMappingRepository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
            .map(m -> new SmartDtos.MerchantMappingResponse(
                m.getId(), m.getMerchantKey(), m.getCategory().getId(), m.getCategory().getName()))
            .toList();
    }

    @Transactional
    public SmartDtos.MerchantMappingResponse learnMerchantExplicit(UUID userId, SmartDtos.LearnMerchantRequest req) {
        Category cat = categoryService.getOwnedCategoryOrThrow(userId, req.categoryId());
        learnMerchantCategory(userId, req.merchant(), cat);
        String key = normalizeMerchantKey(req.merchant());
        MerchantCategoryMapping saved = merchantMappingRepository.findByUserIdAndMerchantKey(userId, key).orElseThrow();
        return new SmartDtos.MerchantMappingResponse(saved.getId(), saved.getMerchantKey(), cat.getId(), cat.getName());
    }

    @Transactional(readOnly = true)
    public SmartDtos.ParsedTransactionDraft parseNaturalLanguage(UUID userId, String rawText) {
        String text = rawText.trim();
        String lower = text.toLowerCase();

        BigDecimal amount = extractAmount(text, AMOUNT_PATTERN);
        LocalDate date = extractNaturalDate(lower);
        TransactionType type = (lower.contains("salary") || lower.contains("received")
            || lower.contains("income") || lower.contains("credited") || lower.contains("refund"))
            ? TransactionType.INCOME
            : TransactionType.EXPENSE;

        String person = null;
        Matcher personMatcher = PAID_TO_PERSON.matcher(text);
        if (personMatcher.find()) {
            String candidate = personMatcher.group(1);
            if (!KEYWORD_TO_CATEGORY.containsKey(candidate.toLowerCase())) {
                person = candidate;
            }
        }

        List<Account> accounts = accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId);
        Account matchedAccount = matchAccount(lower, accounts);
        PaymentMethod method = inferPaymentMethod(lower, matchedAccount);

        String merchant = inferMerchantFromText(text, person);
        List<Category> categories = categoryRepository.findByUserIdOrderByTypeAscNameAsc(userId);
        Category category = resolveCategory(userId, merchant, lower, type, categories);

        double confidence = amount != null ? 0.88 : 0.45;
        String source = "RULE_BASED";
        if (confidence < 0.6 && llmEnabled) {
            log.debug("LLM NLP fallback flag enabled; keeping deterministic draft if offline");
            source = "RULE_BASED_LLM_READY";
        }

        return new SmartDtos.ParsedTransactionDraft(
            type,
            amount != null ? amount : BigDecimal.ZERO,
            merchant,
            person,
            category != null ? category.getId() : null,
            category != null ? category.getName() : null,
            matchedAccount != null ? matchedAccount.getId() : null,
            matchedAccount != null ? matchedAccount.getName() : null,
            method,
            date,
            person != null ? "Paid to " + person : null,
            confidence,
            source
        );
    }

    @Transactional(readOnly = true)
    public SmartDtos.ParsedTransactionDraft parseSms(UUID userId, String smsText) {
        String text = smsText.trim();
        String lower = text.toLowerCase();

        BigDecimal amount = extractAmount(text, SMS_AMOUNT_PATTERN);
        if (amount == null) {
            amount = extractAmount(text, AMOUNT_PATTERN);
        }

        TransactionType type = (lower.contains("credited") || lower.contains("received") || lower.contains("deposited"))
            && !lower.contains("debited")
            ? TransactionType.INCOME
            : TransactionType.EXPENSE;

        LocalDate date = extractSmsDate(text);
        String merchant = extractSmsMerchant(text);

        List<Account> accounts = accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId);
        Account matchedAccount = matchAccount(lower, accounts);
        PaymentMethod method = inferPaymentMethod(lower, matchedAccount);

        List<Category> categories = categoryRepository.findByUserIdOrderByTypeAscNameAsc(userId);
        Category category = resolveCategory(userId, merchant, lower, type, categories);

        return new SmartDtos.ParsedTransactionDraft(
            type,
            amount != null ? amount : BigDecimal.ZERO,
            merchant,
            null,
            category != null ? category.getId() : null,
            category != null ? category.getName() : null,
            matchedAccount != null ? matchedAccount.getId() : null,
            matchedAccount != null ? matchedAccount.getName() : null,
            method,
            date,
            "Parsed from bank/UPI SMS",
            amount != null ? 0.92 : 0.5,
            "SMS_PARSER"
        );
    }

    private Category resolveCategory(
        UUID userId,
        String merchant,
        String lowerText,
        TransactionType type,
        List<Category> categories
    ) {
        // 1. Check user's learned merchant mappings first
        if (merchant != null && !merchant.isBlank()) {
            String key = normalizeMerchantKey(merchant);
            Optional<MerchantCategoryMapping> learned = merchantMappingRepository.findByUserIdAndMerchantKey(userId, key);
            if (learned.isPresent()) {
                return learned.get().getCategory();
            }
        }
        List<MerchantCategoryMapping> allMappings = merchantMappingRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        for (MerchantCategoryMapping m : allMappings) {
            if (lowerText.contains(m.getMerchantKey())) {
                return m.getCategory();
            }
        }

        // 2. Match built-in keyword map
        for (var entry : KEYWORD_TO_CATEGORY.entrySet()) {
            if (lowerText.contains(entry.getKey())) {
                Optional<Category> hit = categories.stream()
                    .filter(c -> c.getName().equalsIgnoreCase(entry.getValue())
                        && c.getType().name().equals(type.name()))
                    .findFirst();
                if (hit.isPresent()) return hit.get();
            }
        }

        // 3. Match user's category names directly
        for (Category c : categories) {
            if (c.getType().name().equals(type.name()) && lowerText.contains(c.getName().toLowerCase())) {
                return c;
            }
        }

        CategoryType targetType = type == TransactionType.INCOME ? CategoryType.INCOME : CategoryType.EXPENSE;
        return categories.stream()
            .filter(c -> c.getType() == targetType && c.getName().startsWith("Other"))
            .findFirst()
            .orElse(categories.isEmpty() ? null : categories.get(0));
    }

    private Account matchAccount(String lower, List<Account> accounts) {
        if (accounts.isEmpty()) return null;
        if (lower.contains("upi") || lower.contains("vpa") || lower.contains("gpay") || lower.contains("phonepe") || lower.contains("paytm")) {
            return accounts.stream().filter(a -> a.getType() == AccountType.UPI).findFirst().orElse(accounts.get(0));
        }
        if (lower.contains("card") || lower.contains("credit") || lower.contains("visa") || lower.contains("mastercard")) {
            return accounts.stream().filter(a -> a.getType() == AccountType.CARD).findFirst().orElse(accounts.get(0));
        }
        if (lower.contains("cash")) {
            return accounts.stream().filter(a -> a.getType() == AccountType.CASH).findFirst().orElse(accounts.get(0));
        }
        if (lower.contains("bank") || lower.contains("a/c") || lower.contains("acct")) {
            return accounts.stream().filter(a -> a.getType() == AccountType.BANK).findFirst().orElse(accounts.get(0));
        }
        return accounts.get(0);
    }

    private PaymentMethod inferPaymentMethod(String lower, Account acc) {
        if (lower.contains("upi") || lower.contains("vpa") || lower.contains("gpay") || lower.contains("phonepe")) {
            return PaymentMethod.UPI;
        }
        if (lower.contains("card")) return PaymentMethod.CARD;
        if (lower.contains("cash")) return PaymentMethod.CASH;
        if (lower.contains("neft") || lower.contains("imps") || lower.contains("bank") || lower.contains("a/c")) {
            return PaymentMethod.BANK_TRANSFER;
        }
        if (acc != null) {
            return switch (acc.getType()) {
                case UPI -> PaymentMethod.UPI;
                case CARD -> PaymentMethod.CARD;
                case CASH -> PaymentMethod.CASH;
                case BANK -> PaymentMethod.BANK_TRANSFER;
            };
        }
        return PaymentMethod.UPI;
    }

    private BigDecimal extractAmount(String text, Pattern pattern) {
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            String raw = m.group(1).replace(",", "");
            try {
                BigDecimal val = new BigDecimal(raw);
                if (val.compareTo(BigDecimal.ZERO) > 0) return val;
            } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    private LocalDate extractNaturalDate(String lower) {
        LocalDate today = LocalDate.now();
        if (lower.contains("yesterday")) return today.minusDays(1);
        if (lower.contains("day before")) return today.minusDays(2);
        if (lower.contains("last friday")) return today.with(TemporalAdjusters.previous(DayOfWeek.FRIDAY));
        if (lower.contains("last monday")) return today.with(TemporalAdjusters.previous(DayOfWeek.MONDAY));
        return today;
    }

    private LocalDate extractSmsDate(String text) {
        Matcher m = SMS_DATE_PATTERN.matcher(text);
        if (m.find()) {
            String raw = m.group(1).replace("/", "-");
            for (String pattern : List.of("dd-MM-yyyy", "dd-MM-yy", "yyyy-MM-dd")) {
                try {
                    return LocalDate.parse(raw, DateTimeFormatter.ofPattern(pattern));
                } catch (Exception ignored) {}
            }
        }
        return LocalDate.now();
    }

    private String extractSmsMerchant(String text) {
        Matcher m = SMS_VPA_OR_MERCHANT.matcher(text);
        if (m.find()) {
            for (int g = 1; g <= m.groupCount(); g++) {
                if (m.group(g) != null && !m.group(g).isBlank()) {
                    return m.group(g).trim();
                }
            }
        }
        return "Bank/UPI Merchant";
    }

    private String inferMerchantFromText(String text, String person) {
        if (person != null) return person;
        String cleaned = text
            .replaceAll("(?i)\\b(rs\\.?|inr|upi|card|cash|bank|yesterday|today|for|paid|spent|to|at|on)\\b", " ")
            .replaceAll("[0-9]+(?:\\.[0-9]{1,2})?", " ")
            .replaceAll("\\s+", " ")
            .trim();
        if (cleaned.isEmpty()) return "Quick Expense";
        return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
    }

    public static String normalizeMerchantKey(String raw) {
        return raw.trim().toLowerCase().replaceAll("\\s+", " ");
    }
}
