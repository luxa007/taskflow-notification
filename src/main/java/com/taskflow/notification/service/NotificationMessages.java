package com.taskflow.notification.service;

import com.taskflow.notification.events.TaskEvent;

import java.util.Optional;

/** Turns an event into the text the user reads. Same wording the in-process module in Core used. */
public final class NotificationMessages {

    private NotificationMessages() {
    }

    /** Empty for an event type this service does not know (the consumer logs it and skips it). */
    public static Optional<String> forEvent(String eventType, TaskEvent event) {
        if (eventType == null) {
            return Optional.empty();
        }
        String title = String.valueOf(event.taskTitle());
        return switch (eventType) {
            case "TaskAssignedEvent" ->
                    Optional.of("You have been assigned \"%s\"".formatted(title));
            case "TaskSubmittedEvent" ->
                    Optional.of("\"%s\" was submitted for review".formatted(title));
            case "TaskChangesRequestedEvent" ->
                    Optional.of("Changes requested on \"%s\": %s".formatted(title,
                            event.reviewComment() == null ? "" : event.reviewComment()));
            case "TaskCompletedEvent" ->
                    Optional.of("\"%s\" was approved and is now done".formatted(title));
            default -> Optional.empty();
        };
    }
}
