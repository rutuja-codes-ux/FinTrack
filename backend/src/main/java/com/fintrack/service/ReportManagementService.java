package com.fintrack.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.entity.ReportSchedule;
import com.fintrack.domain.entity.ReportShare;
import com.fintrack.domain.entity.ReportTemplate;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.dto.report.ReportDtos;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.ReportScheduleRepository;
import com.fintrack.repository.ReportShareRepository;
import com.fintrack.repository.ReportTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages saved Custom Report templates, scheduled recurring report emails,
 * and expiring read-only shared report snapshots.
 */
@Service
@RequiredArgsConstructor
public class ReportManagementService {

    private final ReportTemplateRepository templateRepository;
    private final ReportScheduleRepository scheduleRepository;
    private final ReportShareRepository shareRepository;
    private final ReportService reportService;
    private final MailNotificationService mailNotificationService;
    private final NotificationService notificationService;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<ReportDtos.TemplateResponse> listTemplates(UUID userId) {
        return templateRepository.findByUserIdOrderByFavoriteDescUpdatedAtDesc(userId).stream()
            .map(this::toTemplateResponse)
            .toList();
    }

    @Transactional
    public ReportDtos.TemplateResponse saveTemplate(UUID userId, ReportDtos.SaveTemplateRequest req) {
        User user = userService.getUserOrThrow(userId);
        ReportTemplate entity = templateRepository.save(ReportTemplate.builder()
            .user(user)
            .name(req.name().trim())
            .description(req.description())
            .reportType(ReportService.normalizeType(req.reportType()))
            .configJson(writeJson(req.config()))
            .favorite(Boolean.TRUE.equals(req.favorite()))
            .lastGeneratedAt(Instant.now())
            .build());
        return toTemplateResponse(entity);
    }

    @Transactional
    public ReportDtos.TemplateResponse toggleFavorite(UUID userId, UUID templateId) {
        ReportTemplate entity = templateRepository.findByIdAndUserId(templateId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Report template not found"));
        entity.setFavorite(!entity.isFavorite());
        return toTemplateResponse(templateRepository.save(entity));
    }

    @Transactional
    public void deleteTemplate(UUID userId, UUID templateId) {
        ReportTemplate entity = templateRepository.findByIdAndUserId(templateId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Report template not found"));
        templateRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public List<ReportDtos.ScheduleResponse> listSchedules(UUID userId) {
        return scheduleRepository.findByUserIdOrderByNextRunDateAsc(userId).stream()
            .map(this::toScheduleResponse)
            .toList();
    }

    @Transactional
    public ReportDtos.ScheduleResponse createSchedule(UUID userId, ReportDtos.CreateScheduleRequest req) {
        userService.requireNonGuest(userId, "schedule recurring email reports");
        User user = userService.getUserOrThrow(userId);
        ReportTemplate tpl = req.templateId() != null
            ? templateRepository.findByIdAndUserId(req.templateId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Template not found"))
            : null;
        String freq = "WEEKLY".equalsIgnoreCase(req.frequency()) ? "WEEKLY" : "MONTHLY";
        LocalDate next = req.nextRunDate() != null
            ? req.nextRunDate()
            : ("WEEKLY".equals(freq) ? LocalDate.now().plusWeeks(1) : LocalDate.now().plusMonths(1));

        ReportSchedule saved = scheduleRepository.save(ReportSchedule.builder()
            .user(user)
            .template(tpl)
            .title(req.title().trim())
            .reportType(ReportService.normalizeType(req.reportType()))
            .frequency(freq)
            .exportFormat(req.exportFormat() != null ? req.exportFormat().toLowerCase() : "pdf")
            .recipientEmail(req.recipientEmail() != null && !req.recipientEmail().isBlank() ? req.recipientEmail() : user.getEmail())
            .nextRunDate(next)
            .active(true)
            .build());
        return toScheduleResponse(saved);
    }

    @Transactional
    public void deleteSchedule(UUID userId, UUID scheduleId) {
        ReportSchedule s = scheduleRepository.findByIdAndUserId(scheduleId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));
        scheduleRepository.delete(s);
    }

    @Scheduled(cron = "0 30 7 * * *")
    @Transactional
    public int dispatchDueScheduledReports() {
        List<ReportSchedule> due = scheduleRepository.findByActiveTrueAndNextRunDateLessThanEqual(LocalDate.now());
        for (ReportSchedule s : due) {
            dispatchSchedule(s);
        }
        return due.size();
    }

    @Transactional
    public ReportDtos.ScheduleResponse runScheduleNow(UUID userId, UUID scheduleId) {
        ReportSchedule s = scheduleRepository.findByIdAndUserId(scheduleId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));
        dispatchSchedule(s);
        return toScheduleResponse(s);
    }

    @Transactional
    public void emailReportToUser(UUID userId, ReportDtos.ReportResponse report) {
        userService.requireNonGuest(userId, "email reports");
        User user = userService.getUserOrThrow(userId);
        String summary = buildEmailBody(report);
        mailNotificationService.sendEmail(user.getEmail(), "FinTrack Report: " + report.metadata().title(), summary);
        notificationService.notify(
            user,
            NotificationType.SYSTEM,
            "Report Emailed: " + report.metadata().title(),
            "Dispatched report summary for " + report.metadata().periodLabel() + " to " + user.getEmail(),
            null
        );
    }

    @Transactional
    public ReportDtos.ShareLinkResponse createShareLink(UUID userId, ReportDtos.ReportResponse report, int expiryHours) {
        userService.requireNonGuest(userId, "share report links");
        User user = userService.getUserOrThrow(userId);
        int boundedHours = Math.max(1, Math.min(720, expiryHours));
        String token = UUID.randomUUID().toString().replace("-", "");
        Instant expires = Instant.now().plus(boundedHours, ChronoUnit.HOURS);

        ReportShare saved = shareRepository.save(ReportShare.builder()
            .user(user)
            .reportType(report.metadata().reportType())
            .title(report.metadata().title())
            .snapshotJson(writeJson(report))
            .token(token)
            .expiresAt(expires)
            .build());
        return new ReportDtos.ShareLinkResponse(saved.getToken(), saved.getReportType(), saved.getTitle(), saved.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public ReportDtos.ReportResponse getSharedSnapshot(String token) {
        ReportShare share = shareRepository.findByToken(token)
            .orElseThrow(() -> new ResourceNotFoundException("Shared report link not found"));
        if (share.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("This shared report link has expired");
        }
        try {
            return objectMapper.readValue(share.getSnapshotJson(), ReportDtos.ReportResponse.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Corrupted shared report snapshot", ex);
        }
    }

    @Transactional
    public ReportDtos.ReportResponse generateForIdOrType(UUID userId, String idOrType, LocalDate startDate, LocalDate endDate, UUID categoryId) {
        try {
            UUID tplId = UUID.fromString(idOrType);
            ReportTemplate tpl = templateRepository.findByIdAndUserId(tplId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Report template not found"));
            tpl.setLastGeneratedAt(Instant.now());
            templateRepository.save(tpl);
            Map<String, Object> cfg = readMap(tpl.getConfigJson());
            ReportDtos.ReportFilterRequest req = new ReportDtos.ReportFilterRequest(
                tpl.getReportType(),
                startDate,
                endDate,
                Boolean.TRUE.equals(cfg.get("comparePrevious")),
                categoryId,
                extractUuidList(cfg.get("accountIds")),
                extractUuidList(cfg.get("categoryIds")),
                extractStringList(cfg.get("tags")),
                extractStringList(cfg.get("metrics")),
                extractStringList(cfg.get("chartTypes")),
                tpl.getName()
            );
            return reportService.generateReport(userId, req);
        } catch (IllegalArgumentException notUuid) {
            ReportDtos.ReportFilterRequest req = new ReportDtos.ReportFilterRequest(
                idOrType, startDate, endDate, true, categoryId, null, null, null, null, null, null
            );
            return reportService.generateReport(userId, req);
        }
    }

    private void dispatchSchedule(ReportSchedule s) {
        ReportDtos.ReportResponse report = generateForIdOrType(
            s.getUser().getId(),
            s.getTemplate() != null ? s.getTemplate().getId().toString() : s.getReportType(),
            null, null, null
        );
        String body = buildEmailBody(report);
        mailNotificationService.sendEmail(s.getRecipientEmail(), "FinTrack Scheduled Report: " + s.getTitle(), body);
        notificationService.notify(
            s.getUser(),
            NotificationType.SYSTEM,
            "Scheduled Report Sent: " + s.getTitle(),
            "Sent " + s.getExportFormat().toUpperCase() + " report to " + s.getRecipientEmail(),
            s.getId()
        );
        s.setLastSentAt(Instant.now());
        s.setNextRunDate("WEEKLY".equals(s.getFrequency())
            ? LocalDate.now().plusWeeks(1)
            : LocalDate.now().plusMonths(1));
        scheduleRepository.save(s);
    }

    private String buildEmailBody(ReportDtos.ReportResponse report) {
        StringBuilder sb = new StringBuilder();
        sb.append(report.metadata().title()).append(" (").append(report.metadata().periodLabel()).append(")\n\n");
        for (ReportDtos.KpiCard k : report.kpis()) {
            sb.append("- ").append(k.label()).append(": ").append(k.formattedValue()).append("\n");
        }
        sb.append("\nInsights:\n");
        for (String i : report.plainEnglishInsights()) {
            sb.append("* ").append(i).append("\n");
        }
        return sb.toString();
    }

    private ReportDtos.TemplateResponse toTemplateResponse(ReportTemplate t) {
        return new ReportDtos.TemplateResponse(
            t.getId(), t.getName(), t.getDescription(), t.getReportType(),
            readMap(t.getConfigJson()), t.isFavorite(), t.getLastGeneratedAt(), t.getUpdatedAt()
        );
    }

    private ReportDtos.ScheduleResponse toScheduleResponse(ReportSchedule s) {
        return new ReportDtos.ScheduleResponse(
            s.getId(), s.getTemplate() != null ? s.getTemplate().getId() : null,
            s.getTitle(), s.getReportType(), s.getFrequency(), s.getExportFormat(),
            s.getRecipientEmail(), s.getNextRunDate(), s.isActive(), s.getLastSentAt()
        );
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Map<String, Object> readMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    private List<UUID> extractUuidList(Object raw) {
        if (!(raw instanceof List<?> list)) return null;
        return list.stream().map(Object::toString).map(UUID::fromString).toList();
    }

    private List<String> extractStringList(Object raw) {
        if (!(raw instanceof List<?> list)) return null;
        return list.stream().map(Object::toString).toList();
    }
}
