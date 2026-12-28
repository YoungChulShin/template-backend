-- 기존 상품은 만든 시각을 알 수 없어 적용하는 시각으로 채운다.
ALTER TABLE products
    ADD COLUMN created_at DATETIME(6) NULL,
    ADD COLUMN updated_at DATETIME(6) NULL;

UPDATE products SET created_at = UTC_TIMESTAMP(6), updated_at = UTC_TIMESTAMP(6);

ALTER TABLE products
    MODIFY COLUMN created_at DATETIME(6) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
