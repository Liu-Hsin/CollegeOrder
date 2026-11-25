package com.collegeorder.security;

import com.collegeorder.account.AccountRole;
import com.collegeorder.common.BizException;
import com.collegeorder.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * 从安全上下文读取当前登录人。控制器不直接碰 SecurityContextHolder。
 */
public final class AuthContext {

    private AuthContext() {
    }

    public static Long currentAccountId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            Jwt jwt = token.getToken();
            try {
                return Long.valueOf(jwt.getSubject());
            } catch (NumberFormatException e) {
                throw new BizException(ErrorCode.TOKEN_INVALID, "令牌主体非法");
            }
        }
        throw new BizException(ErrorCode.UNAUTHORIZED, "未登录或登录已过期");
    }

    public static AccountRole currentRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            String role = token.getToken().getClaimAsString("role");
            if (role != null) {
                return AccountRole.valueOf(role);
            }
        }
        throw new BizException(ErrorCode.UNAUTHORIZED, "未登录或登录已过期");
    }

    /**
     * 公开接口用：带了有效令牌返回角色（permitAll 接口上 Bearer 过滤器仍会解析），
     * 匿名或令牌异常返回 null，不抛错。
     */
    public static AccountRole roleOrNull() {
        try {
            return currentRole();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
