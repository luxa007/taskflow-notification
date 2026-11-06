package com.taskflow.notification.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

/**
 * The payload of every message on taskflow.task-events (contract: Core docs/events.md).
 * All four event types share these fields; reviewComment is only set on TaskChangesRequestedEvent.
 * Unknown extra fields are ignored, so an additive contract change does not break this consumer.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskEvent(
        UUID eventId,
        Instant occurredAt,
        Long taskId,
        String taskTitle,
        Long recipientUserId,
        Long actorUserId,
        String reviewComment) {
}
