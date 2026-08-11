-- Idempotency table for Kafka consumers.
-- Prevents duplicate event processing from at-least-once delivery.
-- Also tracks DLQ events for monitoring and reprocessing.

CREATE TABLE kafka_idempotency (
    topic           VARCHAR(255)  NOT NULL,
    event_id        VARCHAR(255)  NOT NULL,
    consumer_group  VARCHAR(255)  NOT NULL DEFAULT 'default',
    processed_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (topic, event_id, consumer_group)
);

CREATE INDEX idx_kafka_idempotency_processed_at ON kafka_idempotency (processed_at);

-- DLQ tracking for monitoring failed events
CREATE TABLE kafka_dlq_events (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    topic           VARCHAR(255)  NOT NULL,
    consumer_group  VARCHAR(255)  NOT NULL,
    event_id        VARCHAR(255),
    payload_summary TEXT,
    error_message   TEXT,
    retry_count     INT           NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_kafka_dlq_created_at ON kafka_dlq_events (created_at);
CREATE INDEX idx_kafka_dlq_topic ON kafka_dlq_events (topic);
