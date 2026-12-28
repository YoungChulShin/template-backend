-- 기존 주문은 주문일시로 채운다.
ALTER TABLE orders
    ADD COLUMN created_at DATETIME(6) NULL,
    ADD COLUMN updated_at DATETIME(6) NULL;

UPDATE orders SET created_at = ordered_at, updated_at = ordered_at;

ALTER TABLE orders
    MODIFY COLUMN created_at DATETIME(6) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
