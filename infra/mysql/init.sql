CREATE DATABASE member CHARACTER SET utf8mb4;
CREATE DATABASE commerce CHARACTER SET utf8mb4;

CREATE USER 'member'@'%' IDENTIFIED BY 'member-local';
CREATE USER 'commerce'@'%' IDENTIFIED BY 'commerce-local';
GRANT ALL PRIVILEGES ON member.* TO 'member'@'%';
GRANT ALL PRIVILEGES ON commerce.* TO 'commerce'@'%';

USE member;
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

USE commerce;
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
