package com.taskflow.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The consumer side of the cross-service flow, against a real Kafka broker and a real PostgreSQL:
 * a message goes onto taskflow.task-events and the notification shows up in this service's own
 * database and API. Also covers duplicate delivery, bad messages, privacy and authentication.
 * Skipped when Docker is not running (CI fails earlier if Docker is missing).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class NotificationFlowIntegrationTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret";
    private static final String TOPIC = "taskflow.task-events";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("taskflow.jwt.secret", () -> SECRET);
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private KafkaTemplate<String, String> kafka;

    @Test
    void eventBecomesANotificationInThisServicesOwnDatabase() throws Exception {
        send("TaskAssignedEvent", eventJson(UUID.randomUUID(), 1, 41, "Build Login API", null));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(messagesOf(41)).containsExactly("You have been assigned \"Build Login API\""));
    }

    @Test
    void changesRequestedCarriesTheReviewComment() throws Exception {
        send("TaskChangesRequestedEvent", eventJson(UUID.randomUUID(), 2, 46, "Docs", "Add input validation"));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(messagesOf(46)).containsExactly("Changes requested on \"Docs\": Add input validation"));
    }

    @Test
    void aRepeatedEventCreatesOnlyOneNotification() throws Exception {
        UUID same = UUID.randomUUID();
        send("TaskAssignedEvent", eventJson(same, 3, 42, "task-A", null));
        send("TaskAssignedEvent", eventJson(same, 3, 42, "task-A", null));   // duplicate delivery
        send("TaskAssignedEvent", eventJson(UUID.randomUUID(), 4, 42, "task-B", null));

        // One partition, so task-B being visible means the duplicate was already handled.
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(messagesOf(42)).anyMatch(m -> m.contains("task-B")));
        assertThat(messagesOf(42)).hasSize(2);
    }

    @Test
    void badMessagesAreSkippedAndTheConsumerKeepsWorking() throws Exception {
        send("TaskAssignedEvent", "this is not json");
        send("SomethingElseEvent", eventJson(UUID.randomUUID(), 5, 43, "unknown-type", null));
        send("TaskAssignedEvent", "{\"eventId\":\"" + UUID.randomUUID() + "\"}");   // required fields missing
        send("TaskAssignedEvent", eventJson(UUID.randomUUID(), 6, 43, "still-works", null));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(messagesOf(43)).containsExactly("You have been assigned \"still-works\""));
    }

    @Test
    void usersOnlySeeAndMarkTheirOwnNotifications() throws Exception {
        send("TaskCompletedEvent", eventJson(UUID.randomUUID(), 7, 44, "private-task", null));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(messagesOf(44)).hasSize(1));

        long id = notificationsOf(44).get(0).get("id").asLong();

        assertThat(messagesOf(45)).isEmpty();
        mvc.perform(patch("/api/notifications/{id}/read", id).header("Authorization", bearer(45)))
                .andExpect(status().isNotFound());
        assertThat(notificationsOf(44).get(0).get("read").asBoolean()).isFalse();

        mvc.perform(patch("/api/notifications/{id}/read", id).header("Authorization", bearer(44)))
                .andExpect(status().isNoContent());
        assertThat(notificationsOf(44).get(0).get("read").asBoolean()).isTrue();
    }

    @Test
    void theApiRequiresAValidToken() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notifications").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private void send(String eventType, String value) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(TOPIC, "1", value);
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        record.headers().add("schemaVersion", "1".getBytes(StandardCharsets.UTF_8));
        kafka.send(record).get();
    }

    private static String eventJson(UUID eventId, long taskId, long recipient, String title, String comment) {
        String commentField = comment == null ? "" : ",\"reviewComment\":\"" + comment + "\"";
        return "{\"eventId\":\"" + eventId + "\",\"occurredAt\":\"2026-11-06T10:00:00Z\",\"taskId\":" + taskId
                + ",\"taskTitle\":\"" + title + "\",\"recipientUserId\":" + recipient + ",\"actorUserId\":900"
                + commentField + "}";
    }

    private List<JsonNode> notificationsOf(long userId) throws Exception {
        String body = mvc.perform(get("/api/notifications").header("Authorization", bearer(userId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<JsonNode> list = new ArrayList<>();
        json.readTree(body).forEach(list::add);
        return list;
    }

    private List<String> messagesOf(long userId) throws Exception {
        return notificationsOf(userId).stream().map(n -> n.get("message").asText()).toList();
    }

    private static String bearer(long userId) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .subject("user" + userId + "@taskflow.dev")
                .claim("userId", userId)
                .claim("role", "EMPLOYEE")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3_600_000))
                .signWith(key)
                .compact();
        return "Bearer " + token;
    }
}
