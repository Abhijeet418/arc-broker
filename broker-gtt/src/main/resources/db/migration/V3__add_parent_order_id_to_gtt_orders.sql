ALTER TABLE gtt_orders ADD COLUMN parent_order_id UUID;
CREATE INDEX idx_gtt_orders_parent_order_id ON gtt_orders (parent_order_id) WHERE parent_order_id IS NOT NULL;
