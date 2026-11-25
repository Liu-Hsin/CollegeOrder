package com.collegeorder.auth.dto;

import com.collegeorder.account.dto.AccountView;

/**
 * 令牌对响应体：访问令牌 + 刷新令牌明文。
 *
 * <p>与 {@link TokenResponse} 的区别：刷新令牌以明文出现在响应正文里，
 * 供<strong>小程序端</strong>持久化到本地存储（uni.setStorageSync）。
 *
 * <p>Web 端仍然走 {@code /api/auth/login} + httpOnly Cookie，
 * 刷新令牌绝不进入响应正文，避免 XSS 直接窃取。
 * 小程序端没有 DOM 注入面，不存在同等级别的 XSS 风险。
 */
public record TokenPairResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        AccountView account,
        /** 刷新令牌明文，调用方需自行持久化并在刷新时回传 */
        String refreshToken) {

    public static TokenPairResponse of(TokenResponse tokens, String refreshToken) {
        return new TokenPairResponse(
                tokens.tokenType(),
                tokens.accessToken(),
                tokens.expiresIn(),
                tokens.account(),
                refreshToken);
    }
}
