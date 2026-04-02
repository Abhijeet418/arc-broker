-- V1__init_wallet_schema.sql
-- Wallets and transaction ledger

CREATE TABLE wallets (
    wallet_id      UUID PRIMARY KEY,
    user_id        UUID        NOT NULL UNIQUE,
    total_balance  BIGINT      NOT NULL DEFAULT 0,
    locked_balance BIGINT      NOT NULL DEFAULT 0,
    version        BIGINT      NOT NULL DEFAULT 0,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE wallet_transactions (
    txn_id        UUID PRIMARY KEY,
    wallet_id     UUID        NOT NULL REFERENCES wallets(wallet_id),
    type          VARCHAR(20) NOT NULL,
    amount        BIGINT      NOT NULL,
    balance_after BIGINT      NOT NULL,
    reference_id  UUID,
    description   VARCHAR(255),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_wallet_txn_wallet_id ON wallet_transactions(wallet_id);
CREATE INDEX idx_wallet_txn_created_at ON wallet_transactions(created_at);
