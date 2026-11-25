package com.collegeorder.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 微信静默登录请求。
 *
 * <p>{@code code} 来自小程序端 {@code wx.login()}，五分钟内有效且只能用一次，
 * 由服务端拿去换 openid，绝不下发给前端。
 */
public record WxLoginRequest(
        @NotBlank(message = "登录凭证不能为空")
        @Size(max = 256, message = "登录凭证不合法")
        String code) {
}
