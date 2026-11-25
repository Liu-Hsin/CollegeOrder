-- 订单分页的性能修复。两个问题，两种手段。
--
-- 【一】列表翻页出现 filesort
-- 原查询是 WHERE account_id = ? ORDER BY id DESC LIMIT 10，而索引按 created_at 结尾，
-- 排序键与索引对不上，MySQL 只能先取出全部匹配行再排序。
-- 处理办法是把排序键改成 created_at（见 OrderService.listMyOrders / listShopOrders），
-- 让排序与索引尾部对齐，直接反向扫索引、只读前 N 行。
-- 已用 10 万行数据 EXPLAIN 验证：学生列表与「商家+状态」都由 filesort 变为 Backward index scan。
--
-- 之所以不新建 (account_id, id) 这类索引：实测在 10 万行下优化器仍然选择旧索引并排序，
-- 新增索引白占写入开销。对齐排序键更可靠，也不依赖优化器的成本估算。
--
-- 这里只补一个缺口：商家列表不带状态过滤时，现有 (shop_id, status, created_at)
-- 无法按 created_at 有序（status 在中间变化），仍会 filesort。
--
-- 【二】超时任务每分钟全表扫描
-- OrderTimeoutTask 执行 WHERE status = ? AND created_at < ?，条件里没有 shop_id，
-- 而现有索引全部以 shop_id 开头，完全用不上，实测 type=ALL。补 (status, created_at)。
--
-- MySQL 8 的 ADD INDEX 支持在线 DDL，显式声明 INPLACE + LOCK=NONE，避免在低版本上锁表。
ALTER TABLE orders
    ADD KEY idx_order_shop_created (shop_id, created_at),
    ADD KEY idx_order_status_created (status, created_at),
    ALGORITHM = INPLACE,
    LOCK = NONE;
