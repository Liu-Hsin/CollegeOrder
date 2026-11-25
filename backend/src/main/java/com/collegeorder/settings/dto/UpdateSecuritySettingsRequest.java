package com.collegeorder.settings.dto;

/**
 * 局部更新：只提交要改的开关，{@code null} 表示该项保持原样。
 */
public record UpdateSecuritySettingsRequest(
        Boolean registrationEnabled,
        Boolean loginGuardEnabled) {
}
