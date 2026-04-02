-- V2__add_processed_webhooks.sql
-- Tracks exchange trade IDs already processed (idempotency)

CREATE TABLE processed_webhooks (
    trade_id         UUID PRIMARY KEY,
    broker_order_id  UUID         NOT NULL,
    processed_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_processed_webhooks_order ON processed_webhooks(broker_order_id);
