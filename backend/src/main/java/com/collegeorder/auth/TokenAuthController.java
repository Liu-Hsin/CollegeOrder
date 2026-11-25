package com.collegeorder.auth;

import com.collegeorder.auth.dto.LoginRequest;
import com.collegeorder.auth.dto.RefreshTokenRequest;
import com.collegeorder.auth.dto.RegisterRequest;
import com.collegeorder.auth.dto.TokenPairResponse;
import com.collegeorder.auth.dto.WxLoginRequest;
import com.collegeorder.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 小程序端认证通道。
 *
 * <p>与 {@link AuthController} 的区别：本通道<strong>不下发 httpOnly Cookie</strong>，
 * 刷新令牌以明文返回给调用方，由小程序端持久化到本地存储并在刷新时回传。
 *
 * <p>Web 端继续使用 {@code /api/auth/login} 等端点，刷新令牌只走 Cookie，行为完全不变。
 */
@RestController
@RequestMapping("/api/auth/token")
@RequiredArgsConstructor
public class TokenAuthController {

    private final AuthService authService;
    private final WxAuthService wxAuthService;

    @PostMapping("/register")
    public ApiResponse<TokenPairResponse> register(@Valid @RequestBody RegisterRequest request) {
        IssuedTokens tokens = authService.register(request);
        return ApiResponse.ok(TokenPairResponse.of(tokens.response(), tokens.refreshToken()));
    }

    @PostMapping("/login")
    public ApiResponse<TokenPairResponse> login(@Valid @RequestBody LoginRequest request) {
        IssuedTokens tokens = authService.login(request);
        return ApiResponse.ok(TokenPairResponse.of(tokens.response(), tokens.refreshToken()));
    }

    /**
     * 微信静默登录：小程序 wx.login 拿到 code 后调用，用户无需输入任何信息。
     *
     * <p>openid 已存在则直接签发令牌；不存在则自动建一个学生账号后再签发。
     */
    @PostMapping("/wx-login")
    public ApiResponse<TokenPairResponse> wxLogin(@Valid @RequestBody WxLoginRequest request) {
        IssuedTokens tokens = wxAuthService.login(request);
        return ApiResponse.ok(TokenPairResponse.of(tokens.response(), tokens.refreshToken()));
    }

    /**
     * 刷新访问令牌。刷新令牌一次性使用，调用方必须用响应里的新 refreshToken 覆盖本地存储。
     */
    @PostMapping("/refresh")
    public ApiResponse<TokenPairResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        IssuedTokens tokens = authService.refresh(request.refreshToken());
        return ApiResponse.ok(TokenPairResponse.of(tokens.response(), tokens.refreshToken()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ApiResponse.ok();
    }
}
