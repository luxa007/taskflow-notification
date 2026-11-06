package com.taskflow.notification.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskflow.notification.events.TaskEvent;
import com.taskflow.notification.service.NotificationMessages;
import com.taskflow.notification.service.NotificationService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Consumes taskflow.task-events (contract: Core docs/events.md).
 *
 * Bad input is logged and skipped and never crashes the consumer: malformed JSON, missing required
 * fields and unknown event types. A real failure (for example the database being down) is thrown, so
 * the container's error handler retries it (see KafkaConfig).
 */
@Component
public class TaskEventConsumer {

    public static final String TOPIC = "taskflow.task-events";

    private static final Logger log = LoggerFactory.getLogger(TaskEventConsumer.class);

    private final ObjectMapper mapper;
    private final NotificationService service;

    public TaskEventConsumer(ObjectMapper mapper, NotificationService service) {
        this.mapper = mapper;
        this.service = service;
    }

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record) {
        String eventType = header(record, "eventType");

        TaskEvent event = parse(record);
        if (event == null) {
            return;
        }
        if (event.eventId() == null || event.taskId() == null || event.recipientUserId() == null) {
            log.warn("Skipping event with missing required fields at {}-{}@{}",
                    record.topic(), record.partition(), record.offset());
            return;
        }

        Optional<String> message = NotificationMessages.forEvent(eventType, event);
        if (message.isEmpty()) {
            log.warn("Skipping event {} with unknown type '{}'", event.eventId(), eventType);
            return;
        }

        try {
            if (service.recordEvent(eventType, event, message.get())) {
                log.info("Stored {} {} for user {}", eventType, event.eventId(), event.recipientUserId());
            } else {
                log.info("Duplicate event {} ignored", event.eventId());
            }
        } catch (DataIntegrityViolationException ex) {
            // Two deliveries raced on the same eventId and the primary key stopped the second one.
            if (service.isProcessed(event.eventId())) {
                log.info("Duplicate event {} ignored (concurrent delivery)", event.eventId());
            } else {
                throw ex;
            }
        }
    }

    private TaskEvent parse(ConsumerRecord<String, String> record) {
        try {
            return mapper.readValue(record.value(), TaskEvent.class);
        } catch (JsonProcessingException | RuntimeException ex) {
            log.warn("Skipping malformed event at {}-{}@{}: {}",
                    record.topic(), record.partition(), record.offset(), ex.getClass().getSimpleName());
            return null;
        }
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }
}
