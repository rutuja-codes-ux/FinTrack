package com.fintrack.service;

import com.fintrack.domain.entity.Notification;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.NotificationType;
import com.fintrack.dto.notification.NotificationResponse;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;

    @Transactional(readOnly = true)
    public NotificationResponse.CenterResponse list(UUID userId) {
        List<NotificationResponse> items = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)
            .stream()
            .map(this::toResponse)
            .toList();
        long unread = notificationRepository.countByUserIdAndReadFalse(userId);
        return new NotificationResponse.CenterResponse(items, unread);
    }

    @Transactional
    public NotificationResponse markRead(UUID userId, UUID id) {
        Notification notification = notificationRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notification.setRead(true);
        return toResponse(notificationRepository.save(notification));
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notificationRepository.markAllReadByUserId(userId);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Notification notification = notificationRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notificationRepository.delete(notification);
    }

    @Transactional
    public void notify(User user, NotificationType type, String title, String message, UUID referenceId) {
        notificationRepository.save(Notification.builder()
            .user(user)
            .type(type)
            .title(title)
            .message(message)
            .referenceId(referenceId)
            .build());
    }

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
            n.getId(), n.getType(), n.getTitle(), n.getMessage(),
            n.isRead(), n.getReferenceId(), n.getCreatedAt()
        );
    }
}
