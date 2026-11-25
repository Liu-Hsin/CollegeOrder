package com.collegeorder.auth;

import com.collegeorder.auth.dto.TokenResponse;

/**
 * 内部载体：响应体 + 需要写入 httpOnly Cookie 的刷新令牌明文。
 * 只有控制器能接触到 refreshToken，不对外序列化。
 */
public record IssuedTokens(TokenResponse response, String refreshToken) {
}
