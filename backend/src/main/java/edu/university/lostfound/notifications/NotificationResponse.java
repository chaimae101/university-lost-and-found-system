package edu.university.lostfound.notifications;

import java.time.LocalDateTime;

public record NotificationResponse(
        long notificationId,
        String eventType,
        String title,
        String body,
        Long reportId,
        Long claimId,
        Long suggestionId,
        LocalDateTime createdAt,
        LocalDateTime readAt) {
}
