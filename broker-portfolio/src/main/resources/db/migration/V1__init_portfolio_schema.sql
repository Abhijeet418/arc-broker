CREATE TABLE positions (
    position_id     UUID            PRIMARY KEY,
    user_id         UUID            NOT NULL,
    ticker          VARCHAR(20)     NOT NULL,
    qty             BIGINT          NOT NULL DEFAULT 0,
    avg_buy_price   BIGINT          NOT NULL DEFAULT 0,
    realized_pnl    BIGINT          NOT NULL DEFAULT 0,
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, ticker)
);

CREATE INDEX idx_positions_user_id ON positions (user_id);
