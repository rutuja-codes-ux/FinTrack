package com.fintrack.controller;

import com.fintrack.dto.report.ReportDtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.ReportExportService;
import com.fintrack.service.ReportManagementService;
import com.fintrack.service.ReportService;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@Tag(name = "Reports Center", description = "Structured financial statements, analytics deep-dives, exports, templates, and schedules")
public class ReportController {

    private final ReportService reportService;
    private final ReportExportService exportService;
    private final ReportManagementService managementService;
    private final UserService userService;

    @GetMapping("/templates")
    @Operation(summary = "List saved custom report templates")
    public ResponseEntity<List<ReportDtos.TemplateResponse>> listTemplates() {
        return ResponseEntity.ok(managementService.listTemplates(SecurityUtils.currentUserId()));
    }

    @PostMapping("/templates")
    @Operation(summary = "Save a custom report configuration as a reusable template")
    public ResponseEntity<ReportDtos.TemplateResponse> saveTemplate(
        @Valid @RequestBody ReportDtos.SaveTemplateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(managementService.saveTemplate(SecurityUtils.currentUserId(), request));
    }

    @PostMapping("/templates/{id}/favorite")
    @Operation(summary = "Toggle favorite star on a saved report template")
    public ResponseEntity<ReportDtos.TemplateResponse> toggleFavorite(@PathVariable UUID id) {
        return ResponseEntity.ok(managementService.toggleFavorite(SecurityUtils.currentUserId(), id));
    }

    @DeleteMapping("/templates/{id}")
    @Operation(summary = "Delete a saved report template")
    public ResponseEntity<Void> deleteTemplate(@PathVariable UUID id) {
        managementService.deleteTemplate(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/schedules")
    @Operation(summary = "List recurring scheduled report deliveries")
    public ResponseEntity<List<ReportDtos.ScheduleResponse>> listSchedules() {
        return ResponseEntity.ok(managementService.listSchedules(SecurityUtils.currentUserId()));
    }

    @PostMapping("/schedules")
    @Operation(summary = "Create a weekly or monthly scheduled report email")
    public ResponseEntity<ReportDtos.ScheduleResponse> createSchedule(
        @Valid @RequestBody ReportDtos.CreateScheduleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(managementService.createSchedule(SecurityUtils.currentUserId(), request));
    }

    @PostMapping("/schedules/{id}/run")
    @Operation(summary = "Execute a scheduled report delivery immediately")
    public ResponseEntity<ReportDtos.ScheduleResponse> runScheduleNow(@PathVariable UUID id) {
        return ResponseEntity.ok(managementService.runScheduleNow(SecurityUtils.currentUserId(), id));
    }

    @DeleteMapping("/schedules/{id}")
    @Operation(summary = "Delete a scheduled report")
    public ResponseEntity<Void> deleteSchedule(@PathVariable UUID id) {
        managementService.deleteSchedule(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/share")
    @Operation(summary = "Create an expiring read-only shareable report link")
    public ResponseEntity<ReportDtos.ShareLinkResponse> createShareLink(
        @RequestParam(defaultValue = "MONTHLY_STATEMENT") String type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        @RequestParam(defaultValue = "48") int expiryHours
    ) {
        UUID userId = SecurityUtils.currentUserId();
        ReportDtos.ReportResponse report = managementService.generateForIdOrType(userId, type, startDate, endDate, null);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(managementService.createShareLink(userId, report, expiryHours));
    }

    @GetMapping("/shared/{token}")
    @Operation(summary = "Fetch a read-only shared report snapshot by token")
    public ResponseEntity<ReportDtos.ReportResponse> getSharedSnapshot(@PathVariable String token) {
        return ResponseEntity.ok(managementService.getSharedSnapshot(token));
    }

    @GetMapping("/exports/{jobId}")
    @Operation(summary = "Check status or download completed background report export")
    public ResponseEntity<?> getAsyncExport(@PathVariable UUID jobId) {
        ReportExportService.AsyncExportStatus job = exportService.getAsyncJob(jobId);
        if (job == null) return ResponseEntity.notFound().build();
        if (!"READY".equals(job.status())) {
            return ResponseEntity.accepted().body(Map.of("jobId", jobId, "status", job.status()));
        }
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-report." + job.format() + "\"")
            .contentType(mediaTypeFor(job.format()))
            .body(job.bytes());
    }

    @GetMapping("/{type}")
    @Operation(summary = "Generate a structured report model for any built-in report type")
    public ResponseEntity<ReportDtos.ReportResponse> getReport(
        @PathVariable String type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        @RequestParam(defaultValue = "true") boolean comparePrevious,
        @RequestParam(required = false) UUID categoryId,
        @RequestParam(required = false) List<UUID> accountIds,
        @RequestParam(required = false) List<UUID> categoryIds,
        @RequestParam(required = false) List<String> tags
    ) {
        if (accountIds == null && categoryIds == null && tags == null) {
            try {
                UUID.fromString(type);
                return ResponseEntity.ok(managementService.generateForIdOrType(
                    SecurityUtils.currentUserId(), type, startDate, endDate, categoryId));
            } catch (IllegalArgumentException ignored) {}
        }
        ReportDtos.ReportFilterRequest req = new ReportDtos.ReportFilterRequest(
            type, startDate, endDate, comparePrevious, categoryId, accountIds, categoryIds, tags, null, null, null
        );
        return ResponseEntity.ok(reportService.generateReport(SecurityUtils.currentUserId(), req));
    }

    @PostMapping("/custom")
    @Operation(summary = "Generate a custom filtered financial report")
    public ResponseEntity<ReportDtos.ReportResponse> buildCustom(
        @RequestBody ReportDtos.ReportFilterRequest request
    ) {
        ReportDtos.ReportFilterRequest normalized = new ReportDtos.ReportFilterRequest(
            "CUSTOM",
            request.startDate(),
            request.endDate(),
            request.comparePrevious(),
            request.categoryId(),
            request.accountIds(),
            request.categoryIds(),
            request.tags(),
            request.metrics(),
            request.chartTypes(),
            request.customTitle()
        );
        return ResponseEntity.ok(reportService.generateReport(SecurityUtils.currentUserId(), normalized));
    }

    @GetMapping("/{id}/export")
    @Operation(summary = "Download report as PDF, Excel (.xlsx), or CSV")
    public ResponseEntity<byte[]> exportReport(
        @PathVariable String id,
        @RequestParam(defaultValue = "pdf") String format,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        @RequestParam(required = false) UUID categoryId
    ) {
        UUID userId = SecurityUtils.currentUserId();
        userService.requireNonGuest(userId, "export your reports");
        ReportDtos.ReportResponse report = managementService.generateForIdOrType(
            userId, id, startDate, endDate, categoryId);
        byte[] bytes = exportService.exportReport(report, format);
        String ext = format.toLowerCase();
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-report." + ext + "\"")
            .contentType(mediaTypeFor(ext))
            .body(bytes);
    }

    @PostMapping("/{id}/export-async")
    @Operation(summary = "Start background report export and notify when ready")
    public ResponseEntity<Map<String, Object>> startAsyncExport(
        @PathVariable String id,
        @RequestParam(defaultValue = "pdf") String format,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        UUID userId = SecurityUtils.currentUserId();
        userService.requireNonGuest(userId, "export your reports");
        ReportDtos.ReportResponse report = managementService.generateForIdOrType(userId, id, startDate, endDate, null);
        UUID jobId = exportService.startAsyncExport(userId, report, format);
        return ResponseEntity.accepted().body(Map.of("jobId", jobId, "status", "PROCESSING"));
    }

    @PostMapping("/{id}/email")
    @Operation(summary = "Email formatted report summary to authenticated user")
    public ResponseEntity<Map<String, String>> emailReport(
        @PathVariable String id,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        UUID userId = SecurityUtils.currentUserId();
        ReportDtos.ReportResponse report = managementService.generateForIdOrType(userId, id, startDate, endDate, null);
        managementService.emailReportToUser(userId, report);
        return ResponseEntity.ok(Map.of("status", "sent"));
    }

    private MediaType mediaTypeFor(String ext) {
        return switch (ext) {
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "csv" -> MediaType.parseMediaType("text/csv");
            case "xlsx", "excel" -> MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
    }
}
