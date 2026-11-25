package com.collegeorder.auth.dto;

import com.collegeorder.account.dto.AccountView;

/**
 * 登录成功返回体。刷新令牌通过 httpOnly Cookie 下发，绝不出现在响应正文里。
 */
public record TokenResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        AccountView account) {
}
