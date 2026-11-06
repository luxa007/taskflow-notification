package com.taskflow.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    private Long recipientUserId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 50)
    private String eventType;

    @Column(name = "task_id", nullable = false, updatable = false)
    private Long taskId;

    @Column(nullable = false, updatable = false, length = 2500)
    private String message;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(String eventType, Long taskId, Long recipientUserId, String message, Instant createdAt) {
        this.eventType = eventType;
        this.taskId = taskId;
        this.recipientUserId = recipientUserId;
        this.message = message;
        this.createdAt = createdAt;
        this.read = false;
    }

    public void markRead() {
        this.read = true;
    }

    public Long getId() { return id; }
    public Long getRecipientUserId() { return recipientUserId; }
    public String getEventType() { return eventType; }
    public Long getTaskId() { return taskId; }
    public String getMessage() { return message; }
    public boolean isRead() { return read; }
    public Instant getCreatedAt() { return createdAt; }
}
