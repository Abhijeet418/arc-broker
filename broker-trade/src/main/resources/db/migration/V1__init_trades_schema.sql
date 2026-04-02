CREATE TABLE trades (
    trade_id            UUID            PRIMARY KEY,
    broker_order_id     UUID            NOT NULL,
    user_id             UUID            NOT NULL,
    exchange_trade_id   UUID            NOT NULL UNIQUE,
    ticker              VARCHAR(20)     NOT NULL,
    side                VARCHAR(4)      NOT NULL,
    price               BIGINT          NOT NULL,
    qty                 BIGINT          NOT NULL,
    traded_at           TIMESTAMPTZ     NOT NULL
);

CREATE INDEX idx_trades_user_id ON trades (user_id);
CREATE INDEX idx_trades_user_ticker ON trades (user_id, ticker);
CREATE INDEX idx_trades_traded_at ON trades (traded_at DESC);
