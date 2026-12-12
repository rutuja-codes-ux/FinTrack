package com.fintrack.service;

import com.fintrack.domain.enums.NotificationType;
import com.fintrack.dto.report.ReportDtos;
import com.fintrack.exception.BadRequestException;
import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.*;
import com.opencsv.CSVWriter;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates A4 branded PDF statements with vector charts & page numbers, multi-sheet Excel (.xlsx) with formulas,
 * CSV exports, and tracked background export jobs directly from the canonical ReportResponse model.
 */
@Service
@RequiredArgsConstructor
public class ReportExportService {

    public record AsyncExportStatus(UUID jobId, String format, String status, byte[] bytes, Instant createdAt) {}

    private final NotificationService notificationService;
    private final UserService userService;
    private final Map<UUID, AsyncExportStatus> asyncJobs = new ConcurrentHashMap<>();

    public byte[] exportReport(ReportDtos.ReportResponse report, String format) {
        if (format == null) return exportPdf(report);
        return switch (format.trim().toLowerCase()) {
            case "pdf" -> exportPdf(report);
            case "xlsx", "excel" -> exportExcel(report);
            case "csv" -> exportCsv(report);
            default -> throw new BadRequestException("Unsupported export format: " + format);
        };
    }

    public UUID startAsyncExport(UUID userId, ReportDtos.ReportResponse report, String format) {
        UUID jobId = UUID.randomUUID();
        asyncJobs.put(jobId, new AsyncExportStatus(jobId, format, "PROCESSING", null, Instant.now()));
        CompletableFuture.runAsync(() -> {
            byte[] data = exportReport(report, format);
            asyncJobs.put(jobId, new AsyncExportStatus(jobId, format, "READY", data, Instant.now()));
            try {
                notificationService.notify(
                    userService.getUserOrThrow(userId),
                    NotificationType.SYSTEM,
                    "Report Export Ready: " + report.metadata().title(),
                    "Your " + format.toUpperCase() + " financial report export has finished generating.",
                    jobId
                );
            } catch (Exception ignored) {}
        });
        return jobId;
    }

    public AsyncExportStatus getAsyncJob(UUID jobId) {
        return asyncJobs.get(jobId);
    }

    public byte[] exportPdf(ReportDtos.ReportResponse report) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 54, 42);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPageEvent(new BrandedPageEvent(report.metadata().title(), report.metadata().currency()));
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(15, 23, 42));
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, new Color(71, 85, 105));
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, new Color(67, 56, 202));
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, new Color(15, 23, 42));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, new Color(30, 41, 59));

            // Cover Header
            Paragraph title = new Paragraph(report.metadata().title(), titleFont);
            title.setSpacingAfter(4);
            doc.add(title);
            Paragraph meta = new Paragraph(
                report.metadata().userName() + "  |  Period: " + report.metadata().periodLabel()
                    + "  |  Currency: " + report.metadata().currency()
                    + "  |  Generated: " + report.metadata().generatedAt().toString().substring(0, 10),
                subFont
            );
            meta.setSpacingAfter(10);
            doc.add(meta);

            // Table of Contents Box
            PdfPTable toc = new PdfPTable(1);
            toc.setWidthPercentage(100);
            toc.setSpacingAfter(12);
            PdfPCell tocCell = new PdfPCell(new Phrase(
                "Contents:  1. Executive Summary   2. Visual Breakdown (Vector)   3. Detailed Ledgers & Top 10   4. Recommendations & Methodology",
                subFont
            ));
            tocCell.setBackgroundColor(new Color(248, 250, 252));
            tocCell.setBorderColor(new Color(226, 232, 240));
            tocCell.setPadding(8);
            toc.addCell(tocCell);
            doc.add(toc);

            // 1. KPI Summary Table
            doc.add(sectionHeading("1. Executive KPIs & Key Insights", h2Font));
            if (!report.kpis().isEmpty()) {
                PdfPTable kpiTable = new PdfPTable(Math.min(3, report.kpis().size()));
                kpiTable.setWidthPercentage(100);
                kpiTable.setSpacingAfter(10);
                for (ReportDtos.KpiCard k : report.kpis()) {
                    PdfPCell cell = new PdfPCell();
                    cell.setPadding(8);
                    cell.setBorderColor(new Color(226, 232, 240));
                    cell.setBackgroundColor(new Color(248, 250, 252));
                    cell.addElement(new Phrase(k.label().toUpperCase(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, new Color(100, 116, 139))));
                    cell.addElement(new Phrase(k.formattedValue(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, new Color(15, 23, 42))));
                    if (k.subtitle() != null) {
                        cell.addElement(new Phrase(k.subtitle(), FontFactory.getFont(FontFactory.HELVETICA, 7.5f, new Color(100, 116, 139))));
                    }
                    kpiTable.addCell(cell);
                }
                int rem = report.kpis().size() % Math.min(3, report.kpis().size());
                if (rem != 0) {
                    for (int i = 0; i < Math.min(3, report.kpis().size()) - rem; i++) {
                        kpiTable.addCell(new PdfPCell());
                    }
                }
                doc.add(kpiTable);
            }

            for (String ins : report.plainEnglishInsights()) {
                Paragraph p = new Paragraph("• " + ins, bodyFont);
                p.setSpacingAfter(3);
                doc.add(p);
            }

            // 2. Vector Chart Rendering
            if (!report.charts().isEmpty()) {
                doc.add(sectionHeading("2. Vector Chart Breakdown", h2Font));
                ReportDtos.ChartSeriesData firstChart = report.charts().get(0);
                drawVectorBarChart(doc, writer, firstChart);
            }

            // 3. Financial Tables & Top Ledger
            doc.add(sectionHeading("3. Detailed Financial Tables", h2Font));
            for (ReportDtos.ReportTable tbl : report.tables()) {
                Paragraph tblTitle = new Paragraph(tbl.title(), boldFont);
                tblTitle.setSpacingBefore(6);
                tblTitle.setSpacingAfter(4);
                doc.add(tblTitle);

                PdfPTable pdfTbl = new PdfPTable(tbl.columns().size());
                pdfTbl.setWidthPercentage(100);
                pdfTbl.setHeaderRows(1);
                for (String col : tbl.columns()) {
                    PdfPCell h = new PdfPCell(new Phrase(col, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE)));
                    h.setBackgroundColor(new Color(55, 48, 163));
                    h.setPadding(5);
                    pdfTbl.addCell(h);
                }
                for (ReportDtos.TableRow row : tbl.rows()) {
                    for (String val : row.cells()) {
                        PdfPCell c = new PdfPCell(new Phrase(val, row.subtotalRow() ? boldFont : bodyFont));
                        c.setPadding(5);
                        if (row.subtotalRow()) c.setBackgroundColor(new Color(241, 245, 249));
                        pdfTbl.addCell(c);
                    }
                }
                if (tbl.totals() != null) {
                    for (String tVal : tbl.totals()) {
                        PdfPCell tc = new PdfPCell(new Phrase(tVal, boldFont));
                        tc.setBackgroundColor(new Color(224, 231, 255));
                        tc.setPadding(5);
                        pdfTbl.addCell(tc);
                    }
                }
                pdfTbl.setSpacingAfter(8);
                doc.add(pdfTbl);
            }

            // 4. Recommendations & Methodology
            doc.add(sectionHeading("4. Observations, Recommendations & Methodology", h2Font));
            for (String tip : report.observations()) {
                Paragraph p = new Paragraph("• " + tip, bodyFont);
                p.setSpacingAfter(3);
                doc.add(p);
            }
            Paragraph meth = new Paragraph("Methodology: " + report.metadata().methodology(), subFont);
            meth.setSpacingBefore(8);
            doc.add(meth);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed generating PDF report", ex);
        }
    }

    private void drawVectorBarChart(Document doc, PdfWriter writer, ReportDtos.ChartSeriesData chart) throws DocumentException {
        List<ReportDtos.ChartPoint> pts = chart.points().stream().limit(6).toList();
        if (pts.isEmpty()) return;

        Paragraph chTitle = new Paragraph(chart.title(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10));
        chTitle.setSpacingAfter(4);
        doc.add(chTitle);

        BigDecimal max = pts.stream()
            .map(p -> p.value().abs())
            .max(BigDecimal::compareTo)
            .orElse(BigDecimal.ONE);
        if (max.compareTo(BigDecimal.ZERO) <= 0) max = BigDecimal.ONE;

        PdfContentByte cb = writer.getDirectContent();
        PdfTemplate template = cb.createTemplate(500, pts.size() * 20f + 12);
        try {
            BaseFont bf = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            float y = pts.size() * 20f - 8;
            for (ReportDtos.ChartPoint pt : pts) {
                template.beginText();
                template.setFontAndSize(bf, 8);
                template.setRGBColorFill(30, 41, 59);
                String lbl = pt.label().length() > 18 ? pt.label().substring(0, 18) : pt.label();
                template.showTextAligned(Element.ALIGN_LEFT, lbl, 4, y + 3, 0);
                template.endText();

                float ratio = pt.value().abs().divide(max, 4, java.math.RoundingMode.HALF_UP).floatValue();
                float barWidth = Math.max(6f, ratio * 260f);
                template.setRGBColorFill(79, 70, 229);
                template.rectangle(135, y, barWidth, 11);
                template.fill();

                template.beginText();
                template.setFontAndSize(bf, 8);
                template.setRGBColorFill(71, 85, 105);
                template.showTextAligned(Element.ALIGN_LEFT, pt.value().toPlainString(), 142 + barWidth, y + 3, 0);
                template.endText();

                y -= 20;
            }
        } catch (Exception ignored) {}

        Image vecImg = Image.getInstance(template);
        vecImg.setSpacingAfter(10);
        doc.add(vecImg);
    }

    public byte[] exportExcel(ReportDtos.ReportResponse report) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font hFont = wb.createFont();
            hFont.setBold(true);
            hFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(hFont);
            headerStyle.setFillForegroundColor(IndexedColors.INDIGO.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Sheet 1: Executive Summary
            Sheet s1 = wb.createSheet("Executive Summary");
            int r = 0;
            Row titleRow = s1.createRow(r++);
            titleRow.createCell(0).setCellValue(report.metadata().title());
            Row periodRow = s1.createRow(r++);
            periodRow.createCell(0).setCellValue("Period: " + report.metadata().periodLabel() + " | User: " + report.metadata().userName());
            r++;

            Row kpiHeader = s1.createRow(r++);
            kpiHeader.createCell(0).setCellValue("KPI Metric");
            kpiHeader.createCell(1).setCellValue("Numeric Value");
            kpiHeader.createCell(2).setCellValue("Formatted");
            kpiHeader.createCell(3).setCellValue("Notes");
            for (int c = 0; c < 4; c++) kpiHeader.getCell(c).setCellStyle(headerStyle);

            int kpiStartRow = r + 1;
            for (ReportDtos.KpiCard k : report.kpis()) {
                Row row = s1.createRow(r++);
                row.createCell(0).setCellValue(k.label());
                row.createCell(1).setCellValue(k.numericValue().doubleValue());
                row.createCell(2).setCellValue(k.formattedValue());
                row.createCell(3).setCellValue(k.subtitle() != null ? k.subtitle() : "");
            }
            if (!report.kpis().isEmpty()) {
                Row formulaRow = s1.createRow(r++);
                formulaRow.createCell(0).setCellValue("Formula Check (SUM Numeric KPIs)");
                Cell sumCell = formulaRow.createCell(1);
                sumCell.setCellFormula("SUM(B" + kpiStartRow + ":B" + (kpiStartRow + report.kpis().size() - 1) + ")");
            }

            // Sheet 2: Financial Tables
            Sheet s2 = wb.createSheet("Financial Tables");
            int tRowIdx = 0;
            for (ReportDtos.ReportTable tbl : report.tables()) {
                Row tTitle = s2.createRow(tRowIdx++);
                tTitle.createCell(0).setCellValue(tbl.title());

                Row hRow = s2.createRow(tRowIdx++);
                for (int c = 0; c < tbl.columns().size(); c++) {
                    Cell hc = hRow.createCell(c);
                    hc.setCellValue(tbl.columns().get(c));
                    hc.setCellStyle(headerStyle);
                }
                for (ReportDtos.TableRow dr : tbl.rows()) {
                    Row excelRow = s2.createRow(tRowIdx++);
                    for (int c = 0; c < dr.cells().size(); c++) {
                        excelRow.createCell(c).setCellValue(dr.cells().get(c));
                    }
                }
                tRowIdx++;
            }

            // Sheet 3: Top Transactions with =SUM formula
            Sheet s3 = wb.createSheet("Top Transactions");
            Row txHead = s3.createRow(0);
            String[] cols = {"Date", "Merchant", "Category", "Account", "Type", "Amount"};
            for (int i = 0; i < cols.length; i++) {
                Cell cell = txHead.createCell(i);
                cell.setCellValue(cols[i]);
                cell.setCellStyle(headerStyle);
            }
            int txRow = 1;
            for (ReportDtos.TransactionRowSummary tx : report.topTransactions()) {
                Row row = s3.createRow(txRow++);
                row.createCell(0).setCellValue(tx.date().toString());
                row.createCell(1).setCellValue(tx.merchant());
                row.createCell(2).setCellValue(tx.categoryName());
                row.createCell(3).setCellValue(tx.accountName());
                row.createCell(4).setCellValue(tx.type());
                row.createCell(5).setCellValue(tx.amount().doubleValue());
            }
            if (!report.topTransactions().isEmpty()) {
                Row totalRow = s3.createRow(txRow);
                totalRow.createCell(0).setCellValue("Total Listed");
                totalRow.createCell(5).setCellFormula("SUM(F2:F" + txRow + ")");
            }

            for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                Sheet sheet = wb.getSheetAt(s);
                for (int col = 0; col < 6; col++) sheet.autoSizeColumn(col);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed generating Excel report", ex);
        }
    }

    public byte[] exportCsv(ReportDtos.ReportResponse report) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             CSVWriter writer = new CSVWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.writeNext(new String[]{report.metadata().title(), report.metadata().periodLabel(), report.metadata().currency()});
            writer.writeNext(new String[]{"KPI", "Value", "Delta%", "Note"});
            for (ReportDtos.KpiCard k : report.kpis()) {
                writer.writeNext(new String[]{
                    k.label(), k.formattedValue(),
                    k.deltaPercent() != null ? k.deltaPercent() + "%" : "", k.subtitle() != null ? k.subtitle() : ""
                });
            }
            for (ReportDtos.ReportTable tbl : report.tables()) {
                writer.writeNext(new String[]{});
                writer.writeNext(new String[]{tbl.title()});
                writer.writeNext(tbl.columns().toArray(String[]::new));
                for (ReportDtos.TableRow row : tbl.rows()) {
                    writer.writeNext(row.cells().toArray(String[]::new));
                }
            }
            writer.flush();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed generating CSV report", ex);
        }
    }

    private Paragraph sectionHeading(String text, Font font) {
        Paragraph p = new Paragraph(text, font);
        p.setSpacingBefore(10);
        p.setSpacingAfter(6);
        return p;
    }

    private static class BrandedPageEvent extends PdfPageEventHelper {
        private final String title;
        private final String currency;
        private PdfTemplate total;
        private BaseFont bf;

        BrandedPageEvent(String title, String currency) {
            this.title = title;
            this.currency = currency;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            total = writer.getDirectContent().createTemplate(30, 16);
            try {
                bf = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            } catch (Exception ignored) {}
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            if (bf == null) return;
            cb.beginText();
            cb.setFontAndSize(bf, 8);
            cb.setRGBColorFill(100, 116, 139);
            cb.showTextAligned(Element.ALIGN_LEFT, "FinTrack Statement · " + title + " (" + currency + ")", 36, 815, 0);
            String pageStr = "Page " + writer.getPageNumber() + " of ";
            cb.showTextAligned(Element.ALIGN_RIGHT, pageStr, 535, 22, 0);
            cb.endText();
            cb.addTemplate(total, 537, 22);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            if (bf == null) return;
            total.beginText();
            total.setFontAndSize(bf, 8);
            total.setRGBColorFill(100, 116, 139);
            total.showText(String.valueOf(writer.getPageNumber()));
            total.endText();
        }
    }
}
