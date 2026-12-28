-- 운영자의 주문 목록은 상태로 거른 뒤 ID 내림차순으로 정렬한다.
ALTER TABLE orders ADD INDEX idx_orders_status_id (status, id);
