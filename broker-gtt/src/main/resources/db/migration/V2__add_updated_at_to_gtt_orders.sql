-- V2__add_updated_at_to_gtt_orders.sql
-- Adds updated_at column for TRIGGERING sweeper and partial index for stuck recovery

ALTER TABLE gtt_orders ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX idx_gtt_triggering ON gtt_orders (status, updated_at) WHERE status = 'TRIGGERING';
