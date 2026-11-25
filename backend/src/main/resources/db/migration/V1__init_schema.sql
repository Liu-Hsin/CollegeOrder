-- 校园订餐系统 - 初始表结构
-- 引擎 InnoDB / 字符集 utf8mb4，适配中文菜品与昵称

CREATE TABLE account (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username      VARCHAR(50)  NOT NULL COMMENT '登录名',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    nickname      VARCHAR(50)  NOT NULL COMMENT '昵称',
    phone         VARCHAR(20)  NULL COMMENT '手机号',
    email         VARCHAR(100) NULL COMMENT '邮箱',
    role          VARCHAR(20)  NOT NULL COMMENT '角色 STUDENT/TEACHER/MERCHANT/ADMIN',
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '状态 ACTIVE/DISABLED',
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_username (username),
    KEY idx_account_role (role)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='统一账号';

CREATE TABLE refresh_token (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    account_id BIGINT      NOT NULL,
    token_hash CHAR(64)    NOT NULL COMMENT '刷新令牌的 SHA-256 摘要',
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_refresh_token_hash (token_hash),
    KEY idx_refresh_account (account_id),
    CONSTRAINT fk_refresh_account FOREIGN KEY (account_id) REFERENCES account (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='刷新令牌';

CREATE TABLE user_address (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    account_id    BIGINT      NOT NULL,
    contact_name  VARCHAR(50) NOT NULL COMMENT '收件人',
    contact_phone VARCHAR(20) NOT NULL,
    area          VARCHAR(50) NOT NULL COMMENT '校区/区域',
    building      VARCHAR(50) NOT NULL COMMENT '宿舍楼',
    room          VARCHAR(50) NOT NULL COMMENT '房间号',
    is_default    TINYINT(1)  NOT NULL DEFAULT 0,
    created_at    DATETIME(6) NOT NULL,
    updated_at    DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_address_account (account_id),
    CONSTRAINT fk_address_account FOREIGN KEY (account_id) REFERENCES account (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='收货地址';

CREATE TABLE restaurant (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(50)  NOT NULL COMMENT '餐厅名称',
    location    VARCHAR(100) NOT NULL COMMENT '位置',
    description VARCHAR(255) NULL,
    image       VARCHAR(255) NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/CLOSED',
    sort_order  INT          NOT NULL DEFAULT 0,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_restaurant_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='校园餐厅';

CREATE TABLE shop (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    restaurant_id  BIGINT       NOT NULL,
    merchant_id    BIGINT       NOT NULL COMMENT '商家账号，一店一商',
    name           VARCHAR(50)  NOT NULL,
    description    VARCHAR(255) NULL,
    logo           VARCHAR(255) NULL,
    phone          VARCHAR(20)  NULL,
    business_hours VARCHAR(50)  NULL COMMENT '营业时间，如 07:00-21:00',
    status         VARCHAR(20)  NOT NULL DEFAULT 'CLOSED' COMMENT 'OPEN/CLOSED',
    audit_status   VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    audit_remark   VARCHAR(255) NULL,
    on_shelf       TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '管理员上架开关',
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shop_merchant (merchant_id),
    KEY idx_shop_restaurant (restaurant_id),
    KEY idx_shop_audit (audit_status),
    CONSTRAINT fk_shop_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurant (id),
    CONSTRAINT fk_shop_merchant FOREIGN KEY (merchant_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='店铺/档口';

CREATE TABLE dish_category (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    shop_id    BIGINT      NOT NULL,
    name       VARCHAR(30) NOT NULL,
    sort_order INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_category_shop (shop_id),
    CONSTRAINT fk_category_shop FOREIGN KEY (shop_id) REFERENCES shop (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='餐品分类';

CREATE TABLE dish (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    shop_id     BIGINT        NOT NULL,
    category_id BIGINT        NULL,
    name        VARCHAR(100)  NOT NULL,
    description VARCHAR(255)  NULL,
    image       VARCHAR(255)  NULL,
    price       DECIMAL(10, 2) NOT NULL,
    stock       INT           NOT NULL DEFAULT 0,
    status      VARCHAR(20)   NOT NULL DEFAULT 'ON_SALE' COMMENT 'ON_SALE/OFF_SALE',
    sales_count INT           NOT NULL DEFAULT 0,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY idx_dish_shop (shop_id),
    KEY idx_dish_status (status),
    CONSTRAINT fk_dish_shop FOREIGN KEY (shop_id) REFERENCES shop (id) ON DELETE CASCADE,
    CONSTRAINT fk_dish_category FOREIGN KEY (category_id) REFERENCES dish_category (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='餐品';

CREATE TABLE orders (
    id               BIGINT         NOT NULL AUTO_INCREMENT,
    order_no         VARCHAR(32)    NOT NULL COMMENT '业务订单号',
    account_id       BIGINT         NOT NULL,
    shop_id          BIGINT         NOT NULL,
    order_type       VARCHAR(20)    NOT NULL DEFAULT 'PICKUP' COMMENT 'PICKUP/DELIVERY',
    address_snapshot VARCHAR(255)   NULL COMMENT '下单时的地址快照',
    total_amount     DECIMAL(10, 2) NOT NULL,
    status           VARCHAR(20)    NOT NULL COMMENT '见 OrderStatus',
    remark           VARCHAR(255)   NULL,
    pickup_code      VARCHAR(8)     NULL COMMENT '取餐码',
    created_at       DATETIME(6)    NOT NULL,
    paid_at          DATETIME(6)    NULL,
    accepted_at      DATETIME(6)    NULL,
    ready_at         DATETIME(6)    NULL,
    completed_at     DATETIME(6)    NULL,
    cancelled_at     DATETIME(6)    NULL,
    cancel_reason    VARCHAR(255)   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_order_account (account_id, created_at),
    KEY idx_order_shop (shop_id, status, created_at),
    CONSTRAINT fk_order_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_order_shop FOREIGN KEY (shop_id) REFERENCES shop (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='订单主表';

CREATE TABLE order_item (
    id         BIGINT         NOT NULL AUTO_INCREMENT,
    order_id   BIGINT         NOT NULL,
    dish_id    BIGINT         NOT NULL,
    dish_name  VARCHAR(100)   NOT NULL COMMENT '下单时快照',
    dish_price DECIMAL(10, 2) NOT NULL COMMENT '下单时快照',
    quantity   INT            NOT NULL,
    subtotal   DECIMAL(10, 2) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_item_order (order_id),
    CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT ='订单明细';
