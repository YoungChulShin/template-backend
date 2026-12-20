-- 주문 변경을 낙관적 잠금으로 보호한다. 기존 주문은 버전 0에서 시작한다.
ALTER TABLE orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
