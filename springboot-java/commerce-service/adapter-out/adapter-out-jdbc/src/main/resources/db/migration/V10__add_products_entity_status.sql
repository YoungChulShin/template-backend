-- 상품을 삭제해도 예전 주문이 참조하므로 행을 지우지 않고 상태만 바꾼다. 기존 상품은 모두 ACTIVE다.
ALTER TABLE products
    ADD COLUMN entity_status VARCHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    ADD CONSTRAINT ck_products_entity_status CHECK (entity_status IN ('ACTIVE', 'DELETED'));
