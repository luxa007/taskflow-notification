package com.taskflow.notification.service;

import com.taskflow.notification.domain.Notification;
import com.taskflow.notification.domain.ProcessedEvent;
import com.taskflow.notification.errors.NotFoundException;
import com.taskflow.notification.events.TaskEvent;
import com.taskflow.notification.repository.NotificationRepository;
import com.taskflow.notification.repository.ProcessedEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private static final int MAX_MESSAGE_LENGTH = 2500;

    private final NotificationRepository notifications;
    private final ProcessedEventRepository processedEvents;

    public NotificationService(NotificationRepository notifications, ProcessedEventRepository processedEvents) {
        this.notifications = notifications;
        this.processedEvents = processedEvents;
    }

    /**
     * Stores the notification and marks the event as processed in ONE transaction, so an event is
     * never marked processed without its notification (docs/events.md, rule 4).
     *
     * @return false when the event was already processed (nothing is created)
     */
    @Transactional
    public boolean recordEvent(String eventType, TaskEvent event, String message) {
        if (processedEvents.existsById(event.eventId())) {
            return false;
        }
        // Flush now: a concurrent duplicate fails here on the primary key, before anything else is written.
        processedEvents.saveAndFlush(new ProcessedEvent(event.eventId()));
        Instant createdAt = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        notifications.save(new Notification(
                eventType, event.taskId(), event.recipientUserId(), truncate(message), createdAt));
        return true;
    }

    @Transactional(readOnly = true)
    public boolean isProcessed(UUID eventId) {
        return processedEvents.existsById(eventId);
    }

    @Transactional(readOnly = true)
    public List<Notification> listForUser(Long userId) {
        return notifications.findByRecipientUserIdOrderByCreatedAtDescIdDesc(userId);
    }

    /** A user can only mark their own notifications; anyone else's look like they do not exist. */
    @Transactional
    public void markRead(Long notificationId, Long userId) {
        Notification notification = notifications.findByIdAndRecipientUserId(notificationId, userId)
                .orElseThrow(() -> new NotFoundException("Notification not found: " + notificationId));
        notification.markRead();
    }

    private static String truncate(String message) {
        return message.length() <= MAX_MESSAGE_LENGTH
                ? message
                : message.substring(0, MAX_MESSAGE_LENGTH - 3) + "...";
    }
}
