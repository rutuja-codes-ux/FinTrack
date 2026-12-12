package com.fintrack.dto.notification;

import com.fintrack.domain.enums.NotificationType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record NotificationResponse(
    UUID id,
    NotificationType type,
    String title,
    String message,
    boolean read,
    UUID referenceId,
    Instant createdAt
) {
    public record CenterResponse(
        List<NotificationResponse> notifications,
        long unreadCount
    ) {}
}
