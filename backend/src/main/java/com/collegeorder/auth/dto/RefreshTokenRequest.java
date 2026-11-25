package com.collegeorder.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 携带刷新令牌的请求体。
 *
 * <p>小程序端无法读取 httpOnly Cookie，只能把刷新令牌存进本地存储后由此回传。
 */
public record RefreshTokenRequest(
        @NotBlank(message = "刷新令牌不能为空")
        String refreshToken) {
}
