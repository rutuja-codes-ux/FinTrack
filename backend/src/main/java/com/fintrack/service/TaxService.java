package com.fintrack.service;

import com.fintrack.domain.entity.Transaction;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.repository.TransactionRepository;
import com.opencsv.CSVWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/**
 * India Tax Helper: aggregates 80C, 80D, HRA, 80CCD (NPS), and 24(b) deductions against statutory limits.
 */
@Service
@RequiredArgsConstructor
public class TaxService {

    private record SectionDef(String code, String label, BigDecimal limit) {}

    private static final List<SectionDef> SECTIONS = List.of(
        new SectionDef("80C", "Section 80C (PPF, ELSS, LIC, EPF)", new BigDecimal("150000")),
        new SectionDef("80D", "Section 80D (Health Insurance)", new BigDecimal("50000")),
        new SectionDef("HRA", "HRA (House Rent Allowance)", new BigDecimal("300000")),
        new SectionDef("80CCD", "Section 80CCD(1B) (NPS)", new BigDecimal("50000")),
        new SectionDef("24B", "Section 24(b) (Home Loan Interest)", new BigDecimal("200000"))
    );

    private final TransactionRepository transactionRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public Phase6Dtos.TaxSummaryResponse getSummary(UUID userId, int financialYear) {
        User user = userService.getUserOrThrow(userId);
        // Indian Financial Year: April 1 (FY-1) to March 31 (FY), or current calendar fallback if specified
        LocalDate start = LocalDate.of(financialYear - 1, 4, 1);
        LocalDate end = LocalDate.of(financialYear, 3, 31);

        List<Transaction> tagged = transactionRepository.findAllActiveInPeriodWithDetails(userId, start, end)
            .stream()
            .filter(t -> t.getTaxTag() != null && !t.getTaxTag().isBlank())
            .toList();

        // Also include transactions within calendar year if FY window has none yet
        if (tagged.isEmpty()) {
            tagged = transactionRepository.findAllActiveInPeriodWithDetails(
                userId, LocalDate.of(financialYear, 1, 1), LocalDate.of(financialYear, 12, 31)
            ).stream()
                .filter(t -> t.getTaxTag() != null && !t.getTaxTag().isBlank())
                .toList();
        }

        Map<String, BigDecimal> totalsBySection = new HashMap<>();
        List<Phase6Dtos.TaxItem> items = new ArrayList<>();

        for (Transaction tx : tagged) {
            String tag = tx.getTaxTag().trim().toUpperCase();
            totalsBySection.merge(tag, tx.getConvertedAmount(), BigDecimal::add);
            items.add(new Phase6Dtos.TaxItem(
                tx.getId(),
                tx.getTransactionDate(),
                tx.getMerchant(),
                tx.getCategory() != null ? tx.getCategory().getName() : "General",
                tag,
                tx.getConvertedAmount(),
                user.getDefaultCurrency()
            ));
        }

        List<Phase6Dtos.TaxSectionSummary> sections = SECTIONS.stream()
            .map(def -> {
                BigDecimal claimed = totalsBySection.getOrDefault(def.code(), BigDecimal.ZERO);
                BigDecimal remaining = def.limit().subtract(claimed).max(BigDecimal.ZERO);
                double pct = Math.min(100.0, Math.round(claimed.multiply(BigDecimal.valueOf(100))
                    .divide(def.limit(), 2, RoundingMode.HALF_UP).doubleValue() * 10.0) / 10.0);
                return new Phase6Dtos.TaxSectionSummary(def.code(), def.label(), claimed, def.limit(), remaining, pct);
            })
            .toList();

        BigDecimal totalClaimed = items.stream().map(Phase6Dtos.TaxItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Phase6Dtos.TaxSummaryResponse(financialYear, user.getDefaultCurrency(), totalClaimed, sections, items);
    }

    @Transactional(readOnly = true)
    public byte[] exportTaxCsv(UUID userId, int financialYear) {
        Phase6Dtos.TaxSummaryResponse summary = getSummary(userId, financialYear);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             CSVWriter writer = new CSVWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.writeNext(new String[]{"Section", "Date", "Merchant", "Category", "Amount", "Currency"});
            for (var item : summary.transactions()) {
                writer.writeNext(new String[]{
                    item.taxTag(),
                    item.date().toString(),
                    item.merchant() != null ? item.merchant() : "",
                    item.categoryName(),
                    item.amount().toPlainString(),
                    item.currency()
                });
            }
            writer.writeNext(new String[]{});
            writer.writeNext(new String[]{"Section Summary", "Claimed", "Limit", "Remaining"});
            for (var sec : summary.sections()) {
                writer.writeNext(new String[]{
                    sec.sectionCode() + " - " + sec.label(),
                    sec.claimedAmount().toPlainString(),
                    sec.limitAmount().toPlainString(),
                    sec.remainingHeadroom().toPlainString()
                });
            }
            writer.flush();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to export tax report", ex);
        }
    }
}
