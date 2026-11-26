-- 自动接单 + 未接单超时自动退款。
--
-- 背景：此前 PAID 状态没有任何超时兜底，商家关店或不看后台时订单会永远挂在
-- 「待接单」，钱也不退，顾客只能干等。这里把「多久没接单算超时」做成店铺级配置，
-- 由定时任务兜底。
--
-- auto_accept：下单支付成功后立即自动接单（跳过一次人工点击），适合出餐稳定的档口。
-- accept_timeout_minutes：支付成功后多久仍未接单就自动取消并退款。0 表示不自动取消
--                          （慢工出细活的店可以关掉）。
--
-- 取餐码改为「接单时才生成」，所以 (status, paid_at) 这个索引服务于
--   WHERE status = 'PAID' AND paid_at < ?
-- 原有索引都以 shop_id 或 created_at 开头，这个条件用不上。
ALTER TABLE shop
    ADD COLUMN auto_accept TINYINT(1) NOT NULL DEFAULT 0
        COMMENT '是否支付后自动接单',
    ADD COLUMN accept_timeout_minutes INT NOT NULL DEFAULT 15
        COMMENT '支付后未接单自动退款时长（分钟），0 表示不自动取消';

ALTER TABLE orders
    ADD KEY idx_order_status_paid (status, paid_at),
    ALGORITHM = INPLACE,
    LOCK = NONE;
