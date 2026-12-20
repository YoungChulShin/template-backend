-- 한 문장으로 실행해 일부만 적용된 상태가 남지 않도록 한다.
-- order_id 인덱스는 삭제하는 유일 인덱스 대신 외래 키 fk_order_items_order를 받친다.
ALTER TABLE order_items
    ADD INDEX idx_order_items_order_id (order_id),
    DROP CHECK ck_order_items_index,
    DROP INDEX uq_order_items_order_index,
    DROP COLUMN item_index;
