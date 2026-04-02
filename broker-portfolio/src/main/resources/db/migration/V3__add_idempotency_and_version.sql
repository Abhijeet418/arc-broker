-- V3__add_idempotency_and_version.sql
-- Add optimistic locking version column to positions
-- Add processed_trades table for consumer idempotency

ALTER TABLE positions ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE processed_trades (
    trade_id     UUID PRIMARY KEY,
    user_id      UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_processed_trades_user ON processed_trades(user_id);
