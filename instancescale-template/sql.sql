-- ===================================================================
-- InstanceScale Template 数据库初始化脚本
-- 数据库: PostgreSQL
-- Docker Compose 首次启动会自动执行本脚本。已有数据卷不会重跑，
-- 需要重建时执行: docker compose --profile deps down -v
-- ===================================================================

-- 用户表
CREATE TABLE IF NOT EXISTS template_user
(
    id                        int8                      NOT NULL,
    create_user_no            varchar(64) NULL,
    create_user_nickname      varchar(64) NULL,
    create_employee_number    varchar(64) NULL,
    create_employee_name      varchar(64) NULL,
    create_time               timestamp DEFAULT now() NOT NULL,
    modify_user_no            varchar(64) NULL,
    modify_user_nickname      varchar(64) NULL,
    modify_employee_number    varchar(64) NULL,
    modify_employee_name      varchar(64) NULL,
    modify_time               timestamp DEFAULT now() NULL,
    "version"                 int8        DEFAULT 1     NOT NULL,
    deleted                   bool        DEFAULT false NOT NULL,
    user_no                   varchar(64)               NOT NULL,
    phone                     varchar(1024) NULL,
    phone_hash                varchar(64) NULL,
    email                     varchar(1024) NULL,
    email_hash                varchar(64) NULL,
    "password"                varchar(128) NULL,
    avatar_fid                varchar(512) NULL,
    nickname                  varchar(64) NULL,
    bio                       text NULL,
    status                    int2        DEFAULT 1     NOT NULL,
    register_channel          int2                      NOT NULL,
    user_type                 int2                      NOT NULL,
    default_language          varchar(32) NULL,
    email_notice_enabled      bool        DEFAULT true  NOT NULL,
    notification_enabled      bool        DEFAULT true  NOT NULL,
    CONSTRAINT template_user_pkey PRIMARY KEY (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_user_user_no ON template_user USING btree (user_no) WHERE ((deleted = false) AND (status <> 3));
-- 手机号和邮箱库存密文，唯一性只靠查询哈希。
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_user_phone_hash ON template_user USING btree (phone_hash) WHERE ((deleted = false) AND (status <> 3) AND (phone_hash IS NOT NULL) AND (phone_hash <> ''));
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_user_email_hash ON template_user USING btree (email_hash) WHERE ((deleted = false) AND (status <> 3) AND (email_hash IS NOT NULL) AND (email_hash <> ''));
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_user_nickname ON template_user USING btree (nickname) WHERE ((deleted = false) AND (status <> 3) AND (nickname IS NOT NULL) AND (btrim(nickname) <> ''));

COMMENT ON TABLE template_user IS '用户表';

-- 商品表：列名与 ProductPo 对齐
CREATE TABLE IF NOT EXISTS template_product
(
    id                        int8                      NOT NULL,
    create_user_no            varchar(64) NULL,
    create_user_nickname      varchar(64) NULL,
    create_employee_number    varchar(64) NULL,
    create_employee_name      varchar(64) NULL,
    create_time               timestamp DEFAULT now() NOT NULL,
    modify_user_no            varchar(64) NULL,
    modify_user_nickname      varchar(64) NULL,
    modify_employee_number    varchar(64) NULL,
    modify_employee_name      varchar(64) NULL,
    modify_time               timestamp DEFAULT now() NULL,
    "version"                 int8        DEFAULT 1     NOT NULL,
    deleted                   bool        DEFAULT false NOT NULL,
    product_no                varchar(128)              NOT NULL,
    product_name              varchar(256)              NOT NULL,
    category                  varchar(128) NULL,
    price                     numeric(12,2)             NOT NULL,
    stock                     int4        DEFAULT 0     NOT NULL,
    status                    int2        DEFAULT 1     NOT NULL,
    description               text NULL,
    image_url                 varchar(512) NULL,
    sort_order                int4        DEFAULT 0     NOT NULL,
    shelf_time                timestamp NULL,
    unshelf_time              timestamp NULL,
    CONSTRAINT template_product_pkey PRIMARY KEY (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_product_no ON template_product USING btree (product_no) WHERE (deleted = false);

COMMENT ON TABLE template_product IS '商品表';
COMMENT ON COLUMN template_product.status IS '状态: 1-上架 2-下架 3-售罄';

-- 订单表：列名与 OrderPo 对齐
CREATE TABLE IF NOT EXISTS template_order
(
    id                        int8                      NOT NULL,
    create_user_no            varchar(64) NULL,
    create_user_nickname      varchar(64) NULL,
    create_employee_number    varchar(64) NULL,
    create_employee_name      varchar(64) NULL,
    create_time               timestamp DEFAULT now() NOT NULL,
    modify_user_no            varchar(64) NULL,
    modify_user_nickname      varchar(64) NULL,
    modify_employee_number    varchar(64) NULL,
    modify_employee_name      varchar(64) NULL,
    modify_time               timestamp DEFAULT now() NULL,
    "version"                 int8        DEFAULT 1     NOT NULL,
    deleted                   bool        DEFAULT false NOT NULL,
    order_no                  varchar(64)               NOT NULL,
    user_no                   varchar(64)               NOT NULL,
    product_id                int8                      NOT NULL,
    product_name              varchar(256) NULL,
    unit_price                numeric(12,2)             NOT NULL,
    quantity                  int4                      NOT NULL,
    total_amount              numeric(12,2)             NOT NULL,
    status                    int2        DEFAULT 1     NOT NULL,
    address                   varchar(512) NULL,
    remark                    text NULL,
    pay_time                  timestamp NULL,
    deliver_time              timestamp NULL,
    complete_time             timestamp NULL,
    CONSTRAINT template_order_pkey PRIMARY KEY (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_order_no ON template_order USING btree (order_no) WHERE (deleted = false);
CREATE INDEX IF NOT EXISTS idx_order_user_no ON template_order USING btree (user_no);

COMMENT ON TABLE template_order IS '订单表';
COMMENT ON COLUMN template_order.status IS '状态: 1-待支付 2-已支付 3-已发货 4-已完成 5-已取消';

-- 本地消息表
CREATE TABLE IF NOT EXISTS local_message
(
    id                        int8                      NOT NULL,
    create_user_no            varchar(64) NULL,
    create_user_nickname      varchar(64) NULL,
    create_employee_number    varchar(64) NULL,
    create_employee_name      varchar(64) NULL,
    create_time               timestamp DEFAULT now() NOT NULL,
    modify_user_no            varchar(64) NULL,
    modify_user_nickname      varchar(64) NULL,
    modify_employee_number    varchar(64) NULL,
    modify_employee_name      varchar(64) NULL,
    modify_time               timestamp DEFAULT now() NULL,
    "version"                 int8        DEFAULT 1     NOT NULL,
    deleted                   bool        DEFAULT false NOT NULL,
    message_id                varchar(64)               NOT NULL,
    business_key              varchar(128)              NOT NULL,
    message_body              text                      NOT NULL,
    body_class_name           varchar(256)              NOT NULL,
    topic                     varchar(128)              NOT NULL,
    tag                       varchar(128) NULL,
    status                    int2        DEFAULT 0     NOT NULL,
    retry_count               int4        DEFAULT 0     NOT NULL,
    max_retries               int4        DEFAULT 3     NOT NULL,
    error_message             text NULL,
    last_send_time            timestamp NULL,
    next_retry_time           timestamp NULL,
    CONSTRAINT local_message_pkey PRIMARY KEY (id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_local_message_id ON local_message USING btree (message_id);
CREATE INDEX IF NOT EXISTS idx_local_message_status ON local_message USING btree (status, next_retry_time);
CREATE INDEX IF NOT EXISTS idx_local_message_business_key ON local_message USING btree (business_key, topic);

COMMENT ON TABLE local_message IS '本地消息表（可靠消息最终一致性）';
COMMENT ON COLUMN local_message.status IS '状态: 0-PENDING 1-SENT 2-COMPLETED 3-FAILED 4-SENDING';

-- 演示数据：GET /api/product/get?id=1
-- 演示用户手机号和邮箱是明文种子；模板启动后会迁移成密文并写入查询哈希。
INSERT INTO template_product (
    id, product_no, product_name, category, price, stock, status, description, sort_order, shelf_time
) VALUES
    (1, 'SKU-DEMO-001', 'InstanceScale Demo Mug', 'demo', 29.90, 100, 1, '开箱演示商品', 1, now()),
    (2, 'SKU-DEMO-002', 'InstanceScale Demo Tee', 'demo', 79.00, 50, 1, '开箱演示商品', 2, now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO template_user (
    id, user_no, phone, email, password, nickname, status, register_channel, user_type, default_language
) VALUES
    (1, 'U-DEMO-001', '13800000001', 'demo@instancescale.local',
     '$2a$10$DIW3sLR8jH1.8y3VxPa00e.C0r8pY.i/xiyByBH7Eh0cvf.g4pm06',
     'demo-user', 1, 1, 1, 'zh-CN')
ON CONFLICT (id) DO NOTHING;

-- 用户操作日志：模板 @UserLog 消费后落库
CREATE TABLE IF NOT EXISTS template_user_action_log
(
    id              int8                      NOT NULL,
    log_id          varchar(64)               NOT NULL,
    user_no         varchar(64) NULL,
    action_type     varchar(32) NULL,
    action_desc     varchar(256) NULL,
    module          varchar(64) NULL,
    request_url     varchar(512) NULL,
    request_method  varchar(16) NULL,
    client_ip       varchar(64) NULL,
    success         bool NULL,
    duration        int8 NULL,
    trace_id        varchar(128) NULL,
    create_time     timestamp DEFAULT now() NOT NULL,
    CONSTRAINT template_user_action_log_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_user_action_log_id ON template_user_action_log USING btree (log_id);
CREATE INDEX IF NOT EXISTS idx_user_action_log_user_no ON template_user_action_log USING btree (user_no, create_time);
