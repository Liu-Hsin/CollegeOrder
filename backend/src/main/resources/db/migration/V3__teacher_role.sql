-- 教师角色差异：订餐折扣、预约取餐、教师专用餐厅
-- total_amount 仍表示「实付金额」，discount_amount 记录其中优惠了多少，原价 = 两者之和。

ALTER TABLE orders
    ADD COLUMN discount_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '教师优惠金额' AFTER total_amount,
    ADD COLUMN expected_pickup_at DATETIME(6) NULL COMMENT '预约取餐时间，仅教师可设' AFTER pickup_code;

ALTER TABLE restaurant
    ADD COLUMN teacher_only TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=仅教师可见与可下单' AFTER sort_order;
