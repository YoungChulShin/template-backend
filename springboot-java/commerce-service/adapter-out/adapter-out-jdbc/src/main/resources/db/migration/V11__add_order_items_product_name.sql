-- 주문할 때의 상품 이름을 남긴다. 기존 주문은 지금의 상품 이름으로 채운다.
-- 기본값은 이 컬럼을 모르는 이전 서버도 배포하는 동안 주문을 저장할 수 있게 한다.
ALTER TABLE order_items ADD COLUMN product_name VARCHAR(255) NOT NULL DEFAULT '';

UPDATE order_items i JOIN products p ON p.id = i.product_id SET i.product_name = p.name;
