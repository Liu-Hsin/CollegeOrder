-- 微信静默登录：给账号表增加 openid（小程序用户唯一标识）。
-- MySQL 的唯一索引允许多个 NULL，因此存量的密码账号（openid 为 NULL）不受影响，
-- 也不需要用默认值填充，语义上「没有微信绑定」就是 NULL。
ALTER TABLE account
    ADD COLUMN openid VARCHAR(64) NULL COMMENT '微信小程序 openid（静默登录，密码账号为 NULL）' AFTER password_hash,
    ADD UNIQUE KEY uk_account_openid (openid);
