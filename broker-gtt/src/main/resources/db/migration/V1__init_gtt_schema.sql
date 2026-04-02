CREATE TABLE gtt_orders (
    gtt_id          UUID            PRIMARY KEY,
    user_id         UUID            NOT NULL,
    ticker          VARCHAR(20)     NOT NULL,
    trigger_price   BIGINT          NOT NULL,
    compare_type    VARCHAR(3)      NOT NULL,
    order_type      VARCHAR(10)     NOT NULL,
    side            VARCHAR(4)      NOT NULL,
    limit_price     BIGINT,
    qty             BIGINT          NOT NULL,
    locked_amount   BIGINT          NOT NULL DEFAULT 0,
    status          VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    triggered_at    TIMESTAMPTZ
);

CREATE INDEX idx_gtt_user_id ON gtt_orders (user_id);
CREATE INDEX idx_gtt_status_ticker ON gtt_orders (status, ticker) WHERE status = 'PENDING';
