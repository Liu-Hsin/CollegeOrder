package com.collegeorder.auth;

import com.collegeorder.account.Account;
import com.collegeorder.account.AccountRepository;
import com.collegeorder.account.AccountRole;
import com.collegeorder.account.AccountStatus;
import com.collegeorder.account.TeacherReviewStatus;
import com.collegeorder.account.dto.AccountView;
import com.collegeorder.auth.dto.LoginRequest;
import com.collegeorder.auth.dto.RegisterRequest;
import com.collegeorder.auth.dto.TokenResponse;
import com.collegeorder.common.BizException;
import com.collegeorder.common.ErrorCode;
import com.collegeorder.config.AppProperties;
import com.collegeorder.security.JwtService;
import com.collegeorder.security.LoginAttemptGuard;
import com.collegeorder.settings.AppSettingService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证核心逻辑：注册、登录、令牌签发与轮换。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties properties;
    private final LoginAttemptGuard loginAttemptGuard;
    private final AppSettingService appSettingService;

    @Transactional
    public IssuedTokens register(RegisterRequest request) {
        // 开关由管理员在「系统管理」页面控制，关掉后自助注册整体不可用。
        if (!appSettingService.isRegistrationEnabled()) {
            throw BizException.forbidden("注册已关闭，请联系管理员开通账号");
        }
        AccountRole role = parseSelfRegisterRole(request.role());
        if (accountRepository.existsByUsername(request.username())) {
            throw BizException.conflict("用户名已被占用");
        }
        boolean applyTeacher = role == AccountRole.TEACHER;

        Account account = new Account();
        account.setUsername(request.username());
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setNickname(request.nickname());
        account.setPhone(blankToNull(request.phone()));
        account.setEmail(blankToNull(request.email()));
        // 教师身份需要管理员审核：审核通过前账号按学生权限使用，拿不到教师权益
        account.setRole(applyTeacher ? AccountRole.STUDENT : role);
        account.setStatus(AccountStatus.ACTIVE);
        account.setTeacherStatus(applyTeacher ? TeacherReviewStatus.PENDING : TeacherReviewStatus.NONE);
        if (applyTeacher) {
            account.setRealName(requireField(request.realName(), "真实姓名不能为空"));
            account.setStaffNo(requireField(request.staffNo(), "工号不能为空"));
            account.setDepartment(requireField(request.department(), "所属部门不能为空"));
        }
        accountRepository.save(account);

        log.info("新用户注册成功 accountId={} role={} teacherApply={}",
                account.getId(), account.getRole(), applyTeacher);
        return issueTokens(account);
    }

    @Transactional
    public IssuedTokens login(LoginRequest request) {
        String username = request.username() == null ? "" : request.username().trim();
        // 开关在管理端「系统管理」里可关，关掉后不再计数、也不再锁定。
        boolean guardEnabled = appSettingService.isLoginGuardEnabled();
        // 先看是否已被锁定：已锁定的请求不必再走一次 BCrypt，直接 429。
        if (guardEnabled) {
            loginAttemptGuard.checkAllowed(username);
        }

        Account account = accountRepository.findByUsername(request.username())
                .orElseThrow(() -> {
                    // 用户名不存在也计入失败次数，否则「不存在」与「密码错」的
                    // 响应差异会变成账号枚举接口。
                    if (guardEnabled) {
                        loginAttemptGuard.recordFailure(username);
                    }
                    return new BadCredentialsException("用户名或密码错误");
                });

        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            if (guardEnabled) {
                loginAttemptGuard.recordFailure(username);
            }
            throw new BadCredentialsException("用户名或密码错误");
        }
        // 密码对了就清零：避免用户偶尔手滑几次后，下一次正常登录仍被历史计数拖累。
        if (guardEnabled) {
            loginAttemptGuard.recordSuccess(username);
        }

        if (account.getStatus() == AccountStatus.DISABLED) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用，请联系管理员");
        }
        return issueTokens(account);
    }

    /**
     * 刷新令牌一次性使用：校验通过后立即吊销旧的，签发新的。
     */
    @Transactional
    public IssuedTokens refresh(String rawRefreshToken) {
        String hash = jwtService.hashRefreshToken(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BizException(ErrorCode.TOKEN_INVALID, "刷新令牌无效"));

        if (!stored.isUsable()) {
            throw new BizException(ErrorCode.TOKEN_INVALID, "刷新令牌已失效，请重新登录");
        }

        Account account = accountRepository.findById(stored.getAccountId())
                .orElseThrow(() -> new BizException(ErrorCode.TOKEN_INVALID, "账号不存在"));
        if (account.getStatus() == AccountStatus.DISABLED) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }

        stored.setRevokedAt(LocalDateTime.now());
        refreshTokenRepository.save(stored);
        return issueTokens(account);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(jwtService.hashRefreshToken(rawRefreshToken))
                .ifPresent(token -> {
                    token.setRevokedAt(LocalDateTime.now());
                    refreshTokenRepository.save(token);
                });
    }

    @Transactional
    public void logoutAll(Long accountId) {
        refreshTokenRepository.revokeAllOfAccount(accountId, LocalDateTime.now());
    }

    /**
     * 签发访问令牌 + 刷新令牌。
     *
     * <p>包级可见：{@link WxAuthService} 静默登录后复用同一套签发逻辑，
     * 保证微信登录与密码登录拿到的令牌结构完全一致。
     */
    IssuedTokens issueTokens(Account account) {
        String accessToken = jwtService.issueAccessToken(account);
        String rawRefreshToken = jwtService.generateRefreshToken();

        RefreshToken entity = new RefreshToken();
        entity.setAccountId(account.getId());
        entity.setTokenHash(jwtService.hashRefreshToken(rawRefreshToken));
        entity.setExpiresAt(LocalDateTime.now().plus(properties.getJwt().getRefreshTokenTtl()));
        entity.setCreatedAt(LocalDateTime.now());
        refreshTokenRepository.save(entity);

        TokenResponse response = new TokenResponse(
                "Bearer",
                accessToken,
                jwtService.accessTokenTtlSeconds(),
                AccountView.from(account));
        return new IssuedTokens(response, rawRefreshToken);
    }

    private AccountRole parseSelfRegisterRole(String role) {
        AccountRole parsed;
        try {
            parsed = AccountRole.valueOf(role.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw BizException.badRequest("角色只能是 STUDENT 或 TEACHER");
        }
        if (!parsed.isCustomer()) {
            throw BizException.forbidden("商家与管理员账号不支持自助注册");
        }
        return parsed;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 教师认证材料必填校验。 */
    private String requireField(String value, String message) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest(message);
        }
        return value.trim();
    }
}
