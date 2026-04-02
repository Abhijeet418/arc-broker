-- V2__add_processed_trades_and_broker_losses.sql
-- 1) Indexed idempotency table replacing LIKE scans on wallet_transactions.description
-- 2) Broker loss ledger for tracking market-order slippage deficits

CREATE TABLE processed_trades (
    trade_id     UUID PRIMARY KEY,
    user_id      UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE broker_losses (
    loss_id      UUID PRIMARY KEY,
    user_id      UUID        NOT NULL,
    order_id     UUID,
    trade_id     UUID        NOT NULL,
    expected     BIGINT      NOT NULL,
    charged      BIGINT      NOT NULL,
    deficit      BIGINT      NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_broker_losses_created_at ON broker_losses(created_at);
