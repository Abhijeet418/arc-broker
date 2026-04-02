-- V1__init_orders_schema.sql
-- Broker orders and transactional outbox

CREATE TABLE broker_orders (
    broker_order_id  UUID PRIMARY KEY,
    user_id          UUID         NOT NULL,
    exchange_order_id UUID,
    client_order_id  UUID         NOT NULL UNIQUE,
    ticker           VARCHAR(20)  NOT NULL,
    side             VARCHAR(4)   NOT NULL,
    order_type       VARCHAR(10)  NOT NULL,
    price            BIGINT,
    qty              BIGINT       NOT NULL,
    filled_qty       BIGINT       NOT NULL DEFAULT 0,
    locked_amount    BIGINT       NOT NULL DEFAULT 0,
    status           VARCHAR(20)  NOT NULL,
    parent_order_id  UUID         REFERENCES broker_orders(broker_order_id),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_broker_orders_user_id ON broker_orders(user_id);
CREATE INDEX idx_broker_orders_exchange_id ON broker_orders(exchange_order_id);
CREATE INDEX idx_broker_orders_status ON broker_orders(status) WHERE status IN ('OPEN', 'PARTIALLY_FILLED');

CREATE TABLE outbox (
    outbox_id     UUID PRIMARY KEY,
    topic         VARCHAR(50)  NOT NULL,
    partition_key VARCHAR(100) NOT NULL,
    payload       JSONB        NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_outbox_pending ON outbox(created_at) WHERE status = 'PENDING';
