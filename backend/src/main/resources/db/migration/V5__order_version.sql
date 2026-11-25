-- 订单并发控制：给 orders 补乐观锁版本号。
--
-- 背景：取消 / 拒单原先走「读 → 判状态 → 写」，两个并发请求都能读到 PAID，
-- 各自执行一次库存回补，导致 dish.stock 虚增。加 version 后 JPA 写回时会带上
-- `WHERE version = ?`，只有一方能提交，另一方拿到乐观锁冲突并回滚。
--
-- 注意：OrderRepository.cancelIfStatus 是原生 SQL，不经过 JPA 的版本机制，
-- 所以那条语句里手动 `version = version + 1`，否则并发方仍能匹配到旧版本号。

ALTER TABLE orders
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号' AFTER cancel_reason;

-- 取餐码判重按「同店 + 待处理状态」查询，补一个覆盖索引。
ALTER TABLE orders
    ADD KEY idx_order_pickup (shop_id, pickup_code);
