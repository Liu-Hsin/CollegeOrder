package com.collegeorder.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.collegeorder.account.Account;
import com.collegeorder.account.AccountRepository;
import com.collegeorder.account.AccountRole;
import com.collegeorder.account.AccountStatus;
import com.collegeorder.auth.dto.LoginRequest;
import com.collegeorder.auth.dto.RegisterRequest;
import com.collegeorder.common.BizException;
import com.collegeorder.common.ErrorCode;
import com.collegeorder.config.AppProperties;
import com.collegeorder.security.JwtService;
import com.collegeorder.security.LoginAttemptGuard;
import com.collegeorder.settings.AppSettingService;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 校验两个运行时开关是否真的改变了行为。
 *
 * <p>这组用例的意义在于：开关存在不算数，必须证明「关掉之后那条路径确实不再执行」。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private AppProperties properties;
    @Mock
    private LoginAttemptGuard loginAttemptGuard;
    @Mock
    private AppSettingService appSettingService;

    @InjectMocks
    private AuthService authService;

    private static RegisterRequest studentRegister() {
        return new RegisterRequest("newbie", "secret123", "新同学", null, null, "STUDENT",
                null, null, null);
    }

    @Test
    @DisplayName("注册开关关闭时拒绝注册，且不写库")
    void registerRejectedWhenDisabled() {
        when(appSettingService.isRegistrationEnabled()).thenReturn(false);

        BizException ex = assertThrows(BizException.class, () -> authService.register(studentRegister()));

        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("注册已关闭"));
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("限流开关关闭时，密码错误不计数也不锁定")
    void loginGuardDisabledSkipsCounting() {
        when(appSettingService.isLoginGuardEnabled()).thenReturn(false);
        when(accountRepository.findByUsername("student1")).thenReturn(Optional.of(account()));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("student1", "wrong")));

        verify(loginAttemptGuard, never()).checkAllowed(anyString());
        verify(loginAttemptGuard, never()).recordFailure(anyString());
    }

    @Test
    @DisplayName("限流开关关闭时，用户名不存在同样不计数")
    void loginGuardDisabledSkipsCountingForUnknownUser() {
        when(appSettingService.isLoginGuardEnabled()).thenReturn(false);
        when(accountRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("ghost", "whatever")));

        verify(loginAttemptGuard, never()).recordFailure(anyString());
    }

    @Test
    @DisplayName("限流开关开启时，密码错误必须计数")
    void loginGuardEnabledCountsFailure() {
        when(appSettingService.isLoginGuardEnabled()).thenReturn(true);
        when(accountRepository.findByUsername("student1")).thenReturn(Optional.of(account()));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("student1", "wrong")));

        verify(loginAttemptGuard).checkAllowed("student1");
        verify(loginAttemptGuard).recordFailure("student1");
    }

    private Account account() {
        Account account = new Account();
        account.setUsername("student1");
        account.setPasswordHash("$2a$10$abcdefghijklmnopqrstuv");
        account.setNickname("小明");
        account.setRole(AccountRole.STUDENT);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
