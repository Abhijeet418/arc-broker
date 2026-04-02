-- V4__add_broker_order_version_and_filled_cost.sql
-- Optimistic locking for concurrent webhook processing (partial fills)
-- Track cumulative fill cost for correct lock release on partial fills

ALTER TABLE broker_orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE broker_orders ADD COLUMN filled_cost BIGINT NOT NULL DEFAULT 0;
