package com.collegeorder.settings.dto;

/**
 * @param registrationEnabled 是否允许自助注册
 * @param loginGuardEnabled   是否启用登录失败限流
 * @param loginMaxAttempts    连续失败多少次锁定（限流开启时生效，供界面展示）
 * @param loginLockMinutes    锁定时长（分钟）
 */
public record SecuritySettingsView(
        boolean registrationEnabled,
        boolean loginGuardEnabled,
        int loginMaxAttempts,
        int loginLockMinutes) {
}
