package com.fintrack.controller;

import com.fintrack.dto.io.ImportExportDtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.ImportExportService;
import com.fintrack.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/import-export")
@RequiredArgsConstructor
@Tag(name = "Import & Export", description = "CSV bank statement import, auto-categorization rules, CSV/Excel/PDF reports, and JSON backup")
public class ImportExportController {

    private final ImportExportService importExportService;
    private final UserService userService;

    @GetMapping("/rules")
    @Operation(summary = "List auto-categorization rules")
    public ResponseEntity<List<ImportExportDtos.CategorizationRuleResponse>> listRules() {
        return ResponseEntity.ok(importExportService.listRules(SecurityUtils.currentUserId()));
    }

    @PostMapping("/rules")
    @Operation(summary = "Create an auto-categorization keyword rule")
    public ResponseEntity<ImportExportDtos.CategorizationRuleResponse> createRule(
        @Valid @RequestBody ImportExportDtos.CategorizationRuleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(importExportService.createRule(SecurityUtils.currentUserId(), request));
    }

    @DeleteMapping("/rules/{id}")
    @Operation(summary = "Delete an auto-categorization rule")
    public ResponseEntity<Void> deleteRule(@PathVariable UUID id) {
        importExportService.deleteRule(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/csv/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Preview CSV bank statement rows with column mapping and auto-categorization")
    public ResponseEntity<List<ImportExportDtos.CsvPreviewRow>> previewCsv(
        @RequestParam("file") MultipartFile file,
        @RequestParam(defaultValue = "0") int dateCol,
        @RequestParam(defaultValue = "1") int descCol,
        @RequestParam(defaultValue = "2") int amountCol,
        @RequestParam(required = false) Integer typeCol,
        @RequestParam(defaultValue = "true") boolean hasHeader
    ) {
        return ResponseEntity.ok(importExportService.previewCsv(
            SecurityUtils.currentUserId(), file, dateCol, descCol, amountCol, typeCol, hasHeader
        ));
    }

    @PostMapping("/csv/confirm")
    @Operation(summary = "Import confirmed CSV rows into an account")
    public ResponseEntity<Map<String, Integer>> confirmCsv(
        @Valid @RequestBody ImportExportDtos.CsvConfirmImportRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(importExportService.confirmCsvImport(SecurityUtils.currentUserId(), request));
    }

    @GetMapping("/export/csv")
    @Operation(summary = "Export transactions to CSV")
    public ResponseEntity<byte[]> exportCsv(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        UUID userId = SecurityUtils.currentUserId();
        userService.requireNonGuest(userId, "export your data");
        byte[] data = importExportService.exportCsv(userId, startDate, endDate);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-transactions.csv\"")
            .contentType(MediaType.parseMediaType("text/csv"))
            .body(data);
    }

    @GetMapping("/export/excel")
    @Operation(summary = "Export transactions to Excel (.xlsx)")
    public ResponseEntity<byte[]> exportExcel(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        UUID userId = SecurityUtils.currentUserId();
        userService.requireNonGuest(userId, "export your data");
        byte[] data = importExportService.exportExcel(userId, startDate, endDate);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-report.xlsx\"")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(data);
    }

    @GetMapping("/export/pdf")
    @Operation(summary = "Export financial statement to PDF")
    public ResponseEntity<byte[]> exportPdf(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        UUID userId = SecurityUtils.currentUserId();
        userService.requireNonGuest(userId, "export your data");
        byte[] data = importExportService.exportPdf(userId, startDate, endDate);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-statement.pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(data);
    }

    @GetMapping("/backup")
    @Operation(summary = "Export complete JSON backup of all user financial data")
    public ResponseEntity<Map<String, Object>> backup() {
        UUID userId = SecurityUtils.currentUserId();
        userService.requireNonGuest(userId, "export your data");
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-backup.json\"")
            .body(importExportService.exportFullBackup(userId));
    }
}
