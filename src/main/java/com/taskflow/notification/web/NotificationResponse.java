package com.taskflow.notification.web;

import com.taskflow.notification.domain.Notification;

import java.time.Instant;

/** What the API returns. Never includes recipientUserId: the caller already knows it is theirs. */
public record NotificationResponse(Long id, String message, boolean read, Instant createdAt,
                                   String eventType, Long taskId) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getMessage(), n.isRead(), n.getCreatedAt(),
                n.getEventType(), n.getTaskId());
    }
}
