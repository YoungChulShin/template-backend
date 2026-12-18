CREATE INDEX idx_order_items_order_id ON order_items (order_id);

ALTER TABLE order_items DROP CHECK ck_order_items_index;
ALTER TABLE order_items DROP INDEX uq_order_items_order_index;
ALTER TABLE order_items DROP COLUMN item_index;
