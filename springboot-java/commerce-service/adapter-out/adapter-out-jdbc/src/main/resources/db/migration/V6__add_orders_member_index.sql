-- 내 주문 목록은 회원으로 거른 뒤 ID 내림차순으로 정렬한다.
ALTER TABLE orders ADD INDEX idx_orders_member_id_id (member_id, id);
