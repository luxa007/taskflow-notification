-- Idempotency: one row per event already turned into a notification.
-- The primary key makes a repeated eventId impossible to store twice.
CREATE TABLE processed_events (
    event_id     UUID PRIMARY KEY,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL
);
