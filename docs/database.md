# DB 스키마

모든 구현이 같은 테이블을 쓴다. MySQL 8.4 기준이며, 마이그레이션을 모두 적용한 결과가 아래와 같아야 한다. 마이그레이션 파일을 나누는 방법과 이력 테이블은 구현마다 달라도 된다.

- 공용 로컬 MySQL은 아래 두 DB를 사용한다. 시작 시 [공용 초기화 SQL](../infra/mysql/init.sql)로 테이블을 만들고, 앱만 교체하면 그 스키마와 데이터를 계속 쓴다.
- 이름 있는 제약과 인덱스는 이름까지 같게 만든다.
- 시각은 UTC 값을 `DATETIME(6)`에 저장한다. 서버나 DB의 시간대 설정에 따라 값이 바뀌면 안 된다.
- 상태는 영문 대문자 문자열로 저장한다.
- 회원, 상품, 주문처럼 애그리거트 루트를 저장하는 테이블에는 생성 시각 `created_at`과 수정 시각 `updated_at`을 둔다. 주문항목은 주문과 함께 만들고 바뀌지 않으므로 두지 않는다. 규칙은 [DATA-10](backend.md#데이터)을 따른다.
- 값의 규칙은 [도메인 정의](domain.md)를 따르고, 코드에서 먼저 검사한다. DB의 제약은 마지막 안전장치다.

## 회원 서비스

DB 이름은 `member`다.

```sql
CREATE TABLE members (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    phone_number VARCHAR(255) CHARACTER SET ascii NOT NULL,
    gender VARCHAR(6) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    registered_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_members_phone_number UNIQUE (phone_number),
    CONSTRAINT ck_members_gender CHECK (gender IN ('MALE', 'FEMALE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

동시에 같은 번호로 가입하면 `uk_members_phone_number`가 하나만 통과시킨다. 이 제약을 위반한 오류는 `DUPLICATE_PHONE_NUMBER`로 바꾼다.

## 상품·주문 서비스

DB 이름은 `commerce`다.

```sql
CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    price DECIMAL(19, 2) NOT NULL,
    stock_quantity INT NOT NULL,
    sale_status VARCHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    entity_status VARCHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    PRIMARY KEY (id),
    CONSTRAINT ck_products_price CHECK (price >= 0),
    CONSTRAINT ck_products_stock_quantity CHECK (stock_quantity >= 0),
    CONSTRAINT ck_products_sale_status CHECK (sale_status IN ('ON_SALE', 'STOPPED')),
    CONSTRAINT ck_products_entity_status CHECK (entity_status IN ('ACTIVE', 'DELETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    status VARCHAR(9) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    ordered_at DATETIME(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_orders_member_id_id (member_id, id),
    INDEX idx_orders_status_id (status, id),
    CONSTRAINT ck_orders_member_id CHECK (member_id > 0),
    CONSTRAINT ck_orders_status CHECK (status IN ('ORDERED', 'SHIPPING', 'DELIVERED', 'CANCELED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE order_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    order_price DECIMAL(19, 2) NOT NULL,
    quantity INT NOT NULL,
    product_name VARCHAR(255) NOT NULL DEFAULT '',
    PRIMARY KEY (id),
    INDEX idx_order_items_order_id (order_id),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_order_items_price CHECK (order_price >= 0),
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

- `products.entity_status`는 삭제 여부다. 예전 주문항목이 참조하므로 행을 지우지 않는다. 삭제할 수 있는 테이블에만 둔다.
- `order_items.product_name`은 주문할 때의 상품 이름이다. 주문을 저장할 때 항상 값을 넣는다. 기본값은 [무중단 스키마 변경](backend.md#데이터)을 위한 것이다. 배포하는 동안 이전 서버가 받은 주문은 빈 문자열로 남으므로, 모든 서버를 바꾼 뒤 다음 배포에서 다시 채운다.
- `orders.version`은 주문을 동시에 바꾸는 것을 막는다. 주문을 바꿀 때 읽은 값과 비교하고 1 올린다.
- `orders.member_id`는 다른 서비스의 회원을 가리키므로 외래 키를 두지 않는다.
- 주문 총액은 저장하지 않고 `order_price × quantity`의 합으로 구한다.
