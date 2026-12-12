package com.fintrack.service;

import com.fintrack.domain.entity.*;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.io.ImportExportDtos;
import com.fintrack.event.TransactionChangedEvent;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.mapper.UserMapper;
import com.fintrack.repository.*;
import com.lowagie.text.Document;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.opencsv.CSVReader;
import com.opencsv.CSVWriter;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Handles bank CSV imports with auto-categorization rules, CSV/Excel/PDF exports, and full user data backup.
 */
@Service
@RequiredArgsConstructor
public class ImportExportService {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("MM/dd/yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy")
    );

    private static final Map<String, String> BUILTIN_KEYWORDS = Map.ofEntries(
        Map.entry("uber", "Transport"),
        Map.entry("lyft", "Transport"),
        Map.entry("starbucks", "Food & Dining"),
        Map.entry("mcdonald", "Food & Dining"),
        Map.entry("swiggy", "Food & Dining"),
        Map.entry("zomato", "Food & Dining"),
        Map.entry("whole foods", "Groceries"),
        Map.entry("walmart", "Groceries"),
        Map.entry("trader joe", "Groceries"),
        Map.entry("netflix", "Subscriptions"),
        Map.entry("spotify", "Subscriptions"),
        Map.entry("amazon", "Shopping"),
        Map.entry("electric", "Utilities & Bills"),
        Map.entry("internet", "Utilities & Bills"),
        Map.entry("rent", "Housing & Rent"),
        Map.entry("pharmacy", "Healthcare"),
        Map.entry("salary", "Salary"),
        Map.entry("payroll", "Salary")
    );

    private final CategorizationRuleRepository ruleRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final BudgetRepository budgetRepository;
    private final RecurringRuleRepository recurringRuleRepository;
    private final GoalRepository goalRepository;
    private final SplitGroupRepository splitGroupRepository;
    private final SplitExpenseRepository splitExpenseRepository;
    private final AccountService accountService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<ImportExportDtos.CategorizationRuleResponse> listRules(UUID userId) {
        return ruleRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
            .map(r -> new ImportExportDtos.CategorizationRuleResponse(
                r.getId(), r.getKeyword(), r.getCategory().getId(), r.getCategory().getName()))
            .toList();
    }

    @Transactional
    public ImportExportDtos.CategorizationRuleResponse createRule(
        UUID userId, ImportExportDtos.CategorizationRuleRequest request
    ) {
        User user = userService.getUserOrThrow(userId);
        Category category = categoryService.getOwnedCategoryOrThrow(userId, request.categoryId());
        CategorizationRule rule = ruleRepository.save(CategorizationRule.builder()
            .user(user)
            .keyword(request.keyword().trim().toLowerCase())
            .category(category)
            .build());
        return new ImportExportDtos.CategorizationRuleResponse(
            rule.getId(), rule.getKeyword(), category.getId(), category.getName());
    }

    @Transactional
    public void deleteRule(UUID userId, UUID id) {
        CategorizationRule rule = ruleRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Categorization rule not found"));
        ruleRepository.delete(rule);
    }

    @Transactional(readOnly = true)
    public List<ImportExportDtos.CsvPreviewRow> previewCsv(
        UUID userId,
        MultipartFile file,
        int dateCol,
        int descCol,
        int amountCol,
        Integer typeCol,
        boolean hasHeader
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("CSV file is empty");
        }
        List<CategorizationRule> userRules = ruleRepository.findByUserIdOrderByCreatedAtAsc(userId);
        List<Category> userCategories = categoryRepository.findByUserIdOrderByTypeAscNameAsc(userId);
        Category defaultExpenseCat = userCategories.stream()
            .filter(c -> c.getType() == CategoryType.EXPENSE && c.getName().startsWith("Other"))
            .findFirst().orElse(userCategories.get(0));
        Category defaultIncomeCat = userCategories.stream()
            .filter(c -> c.getType() == CategoryType.INCOME && c.getName().startsWith("Other"))
            .findFirst().orElse(userCategories.get(0));

        List<ImportExportDtos.CsvPreviewRow> preview = new ArrayList<>();
        try (CSVReader reader = new CSVReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            List<String[]> rows = reader.readAll();
            int start = hasHeader ? 1 : 0;
            for (int i = start; i < rows.size(); i++) {
                String[] cols = rows.get(i);
                if (cols.length <= Math.max(dateCol, Math.max(descCol, amountCol))) continue;

                LocalDate parsedDate = parseDate(cols[dateCol].trim());
                String desc = cols[descCol].trim();
                BigDecimal rawAmt = parseAmount(cols[amountCol].trim());
                TransactionType txType = resolveType(rawAmt, typeCol != null && typeCol >= 0 && typeCol < cols.length ? cols[typeCol] : null);
                BigDecimal absAmount = rawAmt.abs();

                Category suggested = matchCategory(
                    desc, txType, userRules, userCategories,
                    txType == TransactionType.INCOME ? defaultIncomeCat : defaultExpenseCat
                );

                preview.add(new ImportExportDtos.CsvPreviewRow(
                    i, parsedDate, desc, absAmount, txType,
                    suggested.getId(), suggested.getName()
                ));
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Failed to parse CSV file: " + ex.getMessage());
        }
        return preview;
    }

    @Transactional
    public Map<String, Integer> confirmCsvImport(UUID userId, ImportExportDtos.CsvConfirmImportRequest request) {
        User user = userService.getUserOrThrow(userId);
        Account account = accountService.getOwnedAccountOrThrow(userId, request.accountId());
        int imported = 0;

        for (ImportExportDtos.CsvImportRow row : request.rows()) {
            Category category = categoryService.getOwnedCategoryOrThrow(userId, row.categoryId());
            BigDecimal converted = currencyService.convert(row.amount(), account.getCurrency(), user.getDefaultCurrency());

            if (row.type() == TransactionType.EXPENSE) {
                account.setBalance(account.getBalance().subtract(row.amount()));
            } else if (row.type() == TransactionType.INCOME) {
                account.setBalance(account.getBalance().add(row.amount()));
            }

            transactionRepository.save(Transaction.builder()
                .user(user)
                .account(account)
                .category(category)
                .type(row.type())
                .amount(row.amount())
                .currency(account.getCurrency())
                .convertedAmount(converted)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .transactionDate(row.date())
                .merchant(row.description())
                .notes("Imported via CSV")
                .build());
            eventPublisher.publishEvent(new TransactionChangedEvent(userId, row.date()));
            imported++;
        }
        accountRepository.save(account);
        return Map.of("imported", imported);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(UUID userId, LocalDate startDate, LocalDate endDate) {
        List<Transaction> txs = loadExportTransactions(userId, startDate, endDate);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             CSVWriter writer = new CSVWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.writeNext(new String[]{"Date", "Type", "Category", "Account", "Merchant", "Amount", "Currency", "Payment Method", "Notes"});
            for (Transaction tx : txs) {
                writer.writeNext(new String[]{
                    tx.getTransactionDate().toString(),
                    tx.getType().name(),
                    tx.getCategory() != null ? tx.getCategory().getName() : "Transfer",
                    tx.getAccount().getName(),
                    tx.getMerchant() != null ? tx.getMerchant() : "",
                    tx.getAmount().toPlainString(),
                    tx.getCurrency(),
                    tx.getPaymentMethod().name(),
                    tx.getNotes() != null ? tx.getNotes() : ""
                });
            }
            writer.flush();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("CSV export failed", ex);
        }
    }

    @Transactional(readOnly = true)
    public byte[] exportExcel(UUID userId, LocalDate startDate, LocalDate endDate) {
        List<Transaction> txs = loadExportTransactions(userId, startDate, endDate);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Transactions");

            CellStyle headerStyle = workbook.createCellStyle();
            org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.INDIGO.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            String[] headers = {"Date", "Type", "Category", "Account", "Merchant", "Amount", "Currency", "Payment Method", "Notes"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (Transaction tx : txs) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(tx.getTransactionDate().toString());
                row.createCell(1).setCellValue(tx.getType().name());
                row.createCell(2).setCellValue(tx.getCategory() != null ? tx.getCategory().getName() : "Transfer");
                row.createCell(3).setCellValue(tx.getAccount().getName());
                row.createCell(4).setCellValue(tx.getMerchant() != null ? tx.getMerchant() : "");
                row.createCell(5).setCellValue(tx.getAmount().doubleValue());
                row.createCell(6).setCellValue(tx.getCurrency());
                row.createCell(7).setCellValue(tx.getPaymentMethod().name());
                row.createCell(8).setCellValue(tx.getNotes() != null ? tx.getNotes() : "");
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Excel export failed", ex);
        }
    }

    @Transactional(readOnly = true)
    public byte[] exportPdf(UUID userId, LocalDate startDate, LocalDate endDate) {
        User user = userService.getUserOrThrow(userId);
        List<Transaction> txs = loadExportTransactions(userId, startDate, endDate);

        BigDecimal totalIncome = txs.stream()
            .filter(t -> t.getType() == TransactionType.INCOME)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalExpense = txs.stream()
            .filter(t -> t.getType() == TransactionType.EXPENSE)
            .map(Transaction::getConvertedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 40, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            var titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(49, 46, 129));
            var subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            var cellHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            var cellFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            doc.add(new Paragraph("FinTrack Financial Statement", titleFont));
            doc.add(new Paragraph(String.format("Account Holder: %s (%s)", user.getFullName(), user.getEmail()), subFont));
            doc.add(new Paragraph(String.format("Total Income: %s %s  |  Total Expense: %s %s  |  Net: %s %s",
                totalIncome, user.getDefaultCurrency(),
                totalExpense, user.getDefaultCurrency(),
                totalIncome.subtract(totalExpense), user.getDefaultCurrency()), subFont));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(5);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1.8f, 1.4f, 2.2f, 2.6f, 1.8f});

            for (String h : List.of("Date", "Type", "Category", "Merchant / Account", "Amount")) {
                PdfPCell cell = new PdfPCell(new Phrase(h, cellHeaderFont));
                cell.setBackgroundColor(new Color(79, 70, 229));
                cell.setPadding(6);
                table.addCell(cell);
            }

            for (Transaction tx : txs) {
                table.addCell(new Phrase(tx.getTransactionDate().toString(), cellFont));
                table.addCell(new Phrase(tx.getType().name(), cellFont));
                table.addCell(new Phrase(tx.getCategory() != null ? tx.getCategory().getName() : "Transfer", cellFont));
                String desc = (tx.getMerchant() != null ? tx.getMerchant() : tx.getAccount().getName());
                table.addCell(new Phrase(desc, cellFont));
                table.addCell(new Phrase(tx.getAmount() + " " + tx.getCurrency(), cellFont));
            }

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("PDF export failed", ex);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> exportFullBackup(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        Map<String, Object> backup = new LinkedHashMap<>();
        backup.put("exportedAt", new Date().toString());
        backup.put("profile", userMapper.toProfileResponse(user));
        backup.put("accounts", accountRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
            .map(a -> Map.of("id", a.getId(), "name", a.getName(), "type", a.getType(), "balance", a.getBalance(), "currency", a.getCurrency()))
            .toList());
        backup.put("categories", categoryRepository.findByUserIdOrderByTypeAscNameAsc(userId).stream()
            .map(c -> Map.of("id", c.getId(), "name", c.getName(), "type", c.getType(), "color", c.getColor(), "icon", c.getIcon()))
            .toList());
        backup.put("transactions", transactionRepository.findByUserIdAndDeletedFalseOrderByTransactionDateDescCreatedAtDesc(userId).stream()
            .map(t -> Map.of(
                "id", t.getId(),
                "date", t.getTransactionDate(),
                "type", t.getType(),
                "amount", t.getAmount(),
                "currency", t.getCurrency(),
                "merchant", t.getMerchant() != null ? t.getMerchant() : "",
                "notes", t.getNotes() != null ? t.getNotes() : ""
            ))
            .toList());
        backup.put("budgets", budgetRepository.findByUserIdOrderByYearDescMonthDesc(userId).stream()
            .map(b -> Map.of("id", b.getId(), "month", b.getMonth(), "year", b.getYear(), "limit", b.getAmountLimit()))
            .toList());
        backup.put("recurringRules", recurringRuleRepository.findByUserIdOrderByNextDueDateAsc(userId).stream()
            .map(r -> Map.of("id", r.getId(), "title", r.getTitle(), "amount", r.getAmount(), "frequency", r.getFrequency(), "nextDueDate", r.getNextDueDate()))
            .toList());
        backup.put("goals", goalRepository.findByUserIdOrderByTargetDateAsc(userId).stream()
            .map(g -> Map.of("id", g.getId(), "name", g.getName(), "target", g.getTargetAmount(), "current", g.getCurrentAmount(), "targetDate", g.getTargetDate()))
            .toList());
        backup.put("splitGroups", splitGroupRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
            .map(g -> Map.of("id", g.getId(), "name", g.getName(), "members", g.getMembersJson()))
            .toList());
        backup.put("splitExpenses", splitExpenseRepository.findByUserIdOrderByExpenseDateDesc(userId).stream()
            .map(e -> Map.of("id", e.getId(), "description", e.getDescription(), "totalAmount", e.getTotalAmount(), "paidBy", e.getPaidBy(), "settled", e.isSettled()))
            .toList());
        return backup;
    }

    private List<Transaction> loadExportTransactions(UUID userId, LocalDate startDate, LocalDate endDate) {
        LocalDate start = startDate != null ? startDate : LocalDate.now().minusYears(1);
        LocalDate end = endDate != null ? endDate : LocalDate.now();
        return transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end);
    }

    private LocalDate parseDate(String raw) {
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(raw, fmt);
            } catch (Exception ignored) {}
        }
        throw new BadRequestException("Unrecognized date format in CSV: " + raw);
    }

    private BigDecimal parseAmount(String raw) {
        String cleaned = raw.replaceAll("[^0-9.-]", "");
        if (cleaned.isEmpty()) {
            throw new BadRequestException("Invalid amount in CSV: " + raw);
        }
        return new BigDecimal(cleaned);
    }

    private TransactionType resolveType(BigDecimal rawAmt, String typeStr) {
        if (typeStr != null && !typeStr.isBlank()) {
            String upper = typeStr.trim().toUpperCase();
            if (upper.contains("CR") || upper.contains("INC") || upper.contains("DEP")) {
                return TransactionType.INCOME;
            }
            if (upper.contains("DR") || upper.contains("EXP") || upper.contains("DEB")) {
                return TransactionType.EXPENSE;
            }
        }
        return rawAmt.compareTo(BigDecimal.ZERO) > 0 ? TransactionType.INCOME : TransactionType.EXPENSE;
    }

    private Category matchCategory(
        String desc,
        TransactionType type,
        List<CategorizationRule> userRules,
        List<Category> categories,
        Category fallback
    ) {
        String lower = desc.toLowerCase();
        for (CategorizationRule rule : userRules) {
            if (lower.contains(rule.getKeyword().toLowerCase())) {
                return rule.getCategory();
            }
        }
        for (var entry : BUILTIN_KEYWORDS.entrySet()) {
            if (lower.contains(entry.getKey())) {
                Optional<Category> match = categories.stream()
                    .filter(c -> c.getName().equalsIgnoreCase(entry.getValue())
                        && c.getType().name().equals(type.name()))
                    .findFirst();
                if (match.isPresent()) return match.get();
            }
        }
        return fallback;
    }
}
