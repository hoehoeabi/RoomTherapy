-- RoomTherapy 초기 기준 스키마 (V1)
-- 대상 엔티티: User, Goods, GoodsImage, Goods3dObject, GoodsAuthCode, DeliveryOrder

CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    kakao_id VARCHAR(255) NOT NULL,
    nickname VARCHAR(255) NOT NULL,
    email VARCHAR(255),
    role VARCHAR(255) NOT NULL,
    is_custom_nickname BOOLEAN NOT NULL,
    recipient_name VARCHAR(255),
    phone VARCHAR(255),
    zipcode VARCHAR(255),
    address VARCHAR(512),
    detail_address VARCHAR(512),
    kakao_access_token VARCHAR(512),
    kakao_refresh_token VARCHAR(512),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_users_kakao_id UNIQUE (kakao_id)
);

CREATE TABLE goods (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    price INT NOT NULL,
    stock_quantity INT NOT NULL,
    status VARCHAR(20) NOT NULL,
    seller_id BIGINT,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_goods_seller FOREIGN KEY (seller_id) REFERENCES users (id)
);

CREATE TABLE goods_images (
    id BIGINT NOT NULL AUTO_INCREMENT,
    goods_id BIGINT NOT NULL,
    image_url VARCHAR(1000) NOT NULL,
    display_order INT NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_goods_images_goods FOREIGN KEY (goods_id) REFERENCES goods (id)
);

CREATE TABLE goods_3d_objects (
    id BIGINT NOT NULL AUTO_INCREMENT,
    goods_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    model_url VARCHAR(1000) NOT NULL,
    thumbnail_url VARCHAR(1000),
    display_order INT NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_goods_3d_objects_goods FOREIGN KEY (goods_id) REFERENCES goods (id)
);

CREATE TABLE goods_auth_code (
    id BIGINT NOT NULL AUTO_INCREMENT,
    goods_id BIGINT NOT NULL,
    code VARCHAR(100) NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_goods_auth_code UNIQUE (goods_id, code),
    CONSTRAINT fk_goods_auth_code_goods FOREIGN KEY (goods_id) REFERENCES goods (id)
);

CREATE INDEX idx_goods_auth_code ON goods_auth_code (goods_id, code);

CREATE TABLE delivery_orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    goods_id BIGINT,
    seller_id BIGINT,
    snapshot_goods_name VARCHAR(100),
    stage_code VARCHAR(100) NOT NULL,
    recipient_name VARCHAR(255) NOT NULL,
    phone VARCHAR(255),
    zipcode VARCHAR(255) NOT NULL,
    address VARCHAR(512) NOT NULL,
    detail_address VARCHAR(512),
    feedback VARCHAR(500),
    status VARCHAR(20) NOT NULL,
    is_modified BOOLEAN NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_delivery_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_delivery_orders_goods FOREIGN KEY (goods_id) REFERENCES goods (id),
    CONSTRAINT fk_delivery_orders_seller FOREIGN KEY (seller_id) REFERENCES users (id)
);

CREATE INDEX idx_delivery_stage_code ON delivery_orders (stage_code);
CREATE INDEX idx_delivery_user_id ON delivery_orders (user_id);
