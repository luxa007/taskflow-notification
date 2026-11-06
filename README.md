# TaskFlow Notification Service

Second service of TaskFlow. It consumes task events from Kafka (`taskflow.task-events`), turns them
into notifications in **its own PostgreSQL database**, and serves them over REST. It never calls Core.
The event contract is `docs/events.md` in the Core repository (owner of the master copy).

## What it does

| Part | Detail |
|---|---|
| Consumer | `TaskEventConsumer`: reads `eventType` header + JSON body, skips malformed / unknown events, retries real failures (DB down) 10 x 2 s |
| Idempotency | `processed_events` table, primary key = `eventId`, written in the SAME transaction as the notification |
| API | `GET /api/notifications` (mine, newest first), `PATCH /api/notifications/{id}/read` (204, 404 for someone else's) |
| Auth | Validates Core's JWT with the shared `JWT_SECRET` (claims: sub=email, userId, role). Never issues tokens |
| Database | Own Flyway migrations from V1 (`notifications`, `processed_events`), Hibernate only validates |

## First-time setup

```bash
# 1. Put the shared contract samples next to the tests (the contract test reads them)
mkdir -p src/test/resources/samples
cp ../taskflow/docs/events/samples/*.json src/test/resources/samples/

# 2. Build and test (the integration test needs Docker running)
mvn clean verify
```

## Run locally

Start Postgres + Kafka from the Core repo (`docker compose up -d` there), then:

```bash
export JWT_SECRET='<the same value Core uses>'     # at least 32 characters; Core's dev default works too
mvn spring-boot:run
```

Defaults: port 8081, database `localhost:5434/notification` (user/password `notification`),
Kafka `localhost:9092`. Override with `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`,
`KAFKA_BOOTSTRAP_SERVERS`.

## Run in Docker Compose (add to Core's docker-compose.yml)

```yaml
  notification-service:
    build: ../taskflow-notification        # path to this project
    environment:
      DATABASE_URL: jdbc:postgresql://notification-postgres:5432/notification
      DATABASE_USERNAME: notification
      DATABASE_PASSWORD: notification
      KAFKA_BOOTSTRAP_SERVERS: kafka:29092
      JWT_SECRET: ${JWT_SECRET}
    depends_on:
      - notification-postgres
      - kafka
    ports:
      - "8081:8081"
    restart: on-failure
```

## Known limits (be ready to explain them)

- A message that still fails after 10 retries is logged and skipped. A dead-letter topic is the next step.
- Core sends events after its transaction commits, without an outbox: if Kafka is down at that moment the event is lost (availability over delivery guarantee).
- One partition, one consumer: ordering per task is guaranteed, throughput is not the goal.
- HS256/HS512 shared secret: any service holding it can also mint tokens.
