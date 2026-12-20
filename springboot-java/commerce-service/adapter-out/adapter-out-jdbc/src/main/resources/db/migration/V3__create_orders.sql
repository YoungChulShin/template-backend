CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    status VARCHAR(9) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    ordered_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT ck_orders_member_id CHECK (member_id > 0),
    CONSTRAINT ck_orders_status CHECK (status IN ('ORDERED', 'SHIPPING', 'DELIVERED', 'CANCELED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE order_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    item_index INT NOT NULL,
    product_id BIGINT NOT NULL,
    order_price DECIMAL(19, 2) NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_order_items_order_index UNIQUE (order_id, item_index),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_order_items_index CHECK (item_index >= 0),
    CONSTRAINT ck_order_items_price CHECK (order_price >= 0),
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
