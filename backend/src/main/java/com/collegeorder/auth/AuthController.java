package com.collegeorder.auth;

import com.collegeorder.account.AccountService;
import com.collegeorder.account.dto.AccountView;
import com.collegeorder.auth.dto.LoginRequest;
import com.collegeorder.auth.dto.RegisterRequest;
import com.collegeorder.auth.dto.TokenResponse;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.common.BizException;
import com.collegeorder.common.ErrorCode;
import com.collegeorder.config.AppProperties;
import com.collegeorder.security.AuthContext;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证入口。
 * <p>刷新令牌只通过 httpOnly Cookie 传输，前端 JS 无法读取，规避 XSS 窃取。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String REFRESH_COOKIE = "refresh_token";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService authService;
    private final AccountService accountService;
    private final AppProperties properties;

    @PostMapping("/register")
    public ApiResponse<TokenResponse> register(@Valid @RequestBody RegisterRequest request,
                                               HttpServletResponse response) {
        IssuedTokens tokens = authService.register(request);
        attachRefreshCookie(response, tokens.refreshToken());
        return ApiResponse.ok(tokens.response());
    }

    @PostMapping("/login")
    public ApiResponse<TokenResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletResponse response) {
        IssuedTokens tokens = authService.login(request);
        attachRefreshCookie(response, tokens.refreshToken());
        return ApiResponse.ok(tokens.response());
    }

    @PostMapping("/refresh")
    public ApiResponse<TokenResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BizException(ErrorCode.TOKEN_INVALID, "缺少刷新令牌，请重新登录");
        }
        IssuedTokens tokens = authService.refresh(refreshToken);
        attachRefreshCookie(response, tokens.refreshToken());
        return ApiResponse.ok(tokens.response());
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        authService.logout(refreshToken);
        clearRefreshCookie(response);
        return ApiResponse.ok();
    }

    @GetMapping("/me")
    public ApiResponse<AccountView> me() {
        return ApiResponse.ok(accountService.getProfile(AuthContext.currentAccountId()));
    }

    private void attachRefreshCookie(HttpServletResponse response, String rawToken) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, rawToken)
                .httpOnly(true)
                .secure(properties.getJwt().isCookieSecure())
                .path(COOKIE_PATH)
                .sameSite("Lax")
                .maxAge(properties.getJwt().getRefreshTokenTtl())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true)
                .secure(properties.getJwt().isCookieSecure())
                .path(COOKIE_PATH)
                .sameSite("Lax")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
