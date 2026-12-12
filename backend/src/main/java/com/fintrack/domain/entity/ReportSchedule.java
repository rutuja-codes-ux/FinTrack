package com.fintrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "report_schedules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportSchedule extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    private ReportTemplate template;

    @Column(nullable = false, length = 140)
    private String title;

    @Column(name = "report_type", nullable = false, length = 40)
    private String reportType;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String frequency = "MONTHLY";

    @Column(name = "export_format", nullable = false, length = 10)
    @Builder.Default
    private String exportFormat = "pdf";

    @Column(name = "recipient_email", length = 255)
    private String recipientEmail;

    @Column(name = "next_run_date", nullable = false)
    private LocalDate nextRunDate;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "last_sent_at")
    private Instant lastSentAt;
}
