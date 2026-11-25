-- 营业时段自动开关店开关：
-- 1 = 由定时任务按 business_hours 自动切换 OPEN/CLOSED（默认，老数据也一并接管）
-- 0 = 只认商家手动切换
ALTER TABLE shop
    ADD COLUMN auto_schedule TINYINT(1) NOT NULL DEFAULT 1 AFTER business_hours;
