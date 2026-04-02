-- V3__add_stop_order_support.sql
-- Support STOP orders handled broker-side (exchange doesn't implement triggers)
-- trigger_price stores the stop trigger price; price stores the limit price for STOP-LIMIT or null for STOP-MARKET

ALTER TABLE broker_orders ADD COLUMN trigger_price BIGINT;

-- Index for efficient lookup of pending stop orders by ticker
CREATE INDEX idx_broker_orders_pending_trigger
    ON broker_orders(ticker) WHERE status = 'PENDING_TRIGGER';
