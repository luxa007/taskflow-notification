package com.taskflow.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.taskflow.notification.events.TaskEvent;
import com.taskflow.notification.service.NotificationMessages;
import java.io.InputStream;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Contract test: parses the sample JSON files that Core publishes (docs/events/samples/) into the
 * consumer's event class. If Core changes a sample and this side has not adopted it, this fails.
 *
 * Before the first run copy the four files from the Core repository:
 *   cp ../taskflow/docs/events/samples/*.json src/test/resources/samples/
 */
class EventSamplesTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @ParameterizedTest
    @ValueSource(strings = {
            "TaskAssignedEvent", "TaskSubmittedEvent", "TaskChangesRequestedEvent", "TaskCompletedEvent"})
    void sampleParsesAndProducesAMessage(String eventType) throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/samples/" + eventType + ".json")) {
            assertThat(in)
                    .as("copy docs/events/samples/*.json from the Core repo into src/test/resources/samples/")
                    .isNotNull();
            TaskEvent event = mapper.readValue(in, TaskEvent.class);

            assertThat(event.eventId()).isNotNull();
            assertThat(event.occurredAt()).isNotNull();
            assertThat(event.taskId()).isNotNull();
            assertThat(event.taskTitle()).isNotBlank();
            assertThat(event.recipientUserId()).isNotNull();
            assertThat(event.actorUserId()).isNotNull();
            if (eventType.equals("TaskChangesRequestedEvent")) {
                assertThat(event.reviewComment()).isNotBlank();
            }

            Optional<String> message = NotificationMessages.forEvent(eventType, event);
            assertThat(message).isPresent();
            assertThat(message.get()).contains(event.taskTitle());
        }
    }

    @org.junit.jupiter.api.Test
    void unknownEventTypeProducesNoMessage() {
        TaskEvent event = new TaskEvent(java.util.UUID.randomUUID(), java.time.Instant.now(), 1L, "T", 2L, 3L, null);
        assertThat(NotificationMessages.forEvent("SomethingElseEvent", event)).isEmpty();
        assertThat(NotificationMessages.forEvent(null, event)).isEmpty();
    }
}
