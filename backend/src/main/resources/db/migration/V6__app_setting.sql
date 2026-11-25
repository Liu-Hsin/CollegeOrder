-- 运行时开关：由管理员在「系统管理」页面调整，改完立即生效，不需要重启服务。
--
-- 不用环境变量是因为这类开关要能随时改：注册发现被刷了要立刻关，
-- 关完又不想为了重新打开而重启一次进程。
CREATE TABLE app_setting (
    setting_key   VARCHAR(100) NOT NULL COMMENT '开关标识，点号分层',
    setting_value VARCHAR(255) NOT NULL COMMENT '值，布尔型存 true/false',
    updated_at    DATETIME(6)  NOT NULL,
    updated_by    BIGINT       NULL COMMENT '最后修改人 account.id，NULL 表示系统初始化',
    PRIMARY KEY (setting_key)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT '运行时开关';

-- 默认值刻意与上线前的行为保持一致：注册开着、登录限流开着。
-- 这样升级本身不会改变任何现有行为，管理员要改才改。
INSERT INTO app_setting (setting_key, setting_value, updated_at, updated_by)
VALUES ('security.registration.enabled', 'true', NOW(6), NULL),
       ('security.login-guard.enabled', 'true', NOW(6), NULL);
