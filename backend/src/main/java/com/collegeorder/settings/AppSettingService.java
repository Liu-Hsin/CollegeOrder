package com.collegeorder.settings;

import com.collegeorder.security.LoginAttemptGuard;
import com.collegeorder.settings.dto.SecuritySettingsView;
import com.collegeorder.settings.dto.UpdateSecuritySettingsRequest;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 运行时开关的读写。
 *
 * <p>登录和注册是高频路径，不该每次都查库，所以这里做了一层进程内缓存；
 * 单实例部署下「写时直接覆盖缓存」就够了。将来上多节点需要改成广播失效或换成 Redis。
 *
 * <p>库里的行缺失时按「开启」兜底，与上线前的行为保持一致——宁可维持现状，
 * 也不要因为一行数据没了就悄悄把注册关掉。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppSettingService {

    /** 允许自助注册。关掉后 /api/auth/register 直接拒绝，只能由管理员建号。 */
    public static final String KEY_REGISTRATION_ENABLED = "security.registration.enabled";

    /** 登录失败限流（单用户名连续失败锁定）。关掉后不再计数、也不锁定。 */
    public static final String KEY_LOGIN_GUARD_ENABLED = "security.login-guard.enabled";

    private final AppSettingRepository repository;

    private final Map<String, Boolean> cache = new ConcurrentHashMap<>();

    public boolean isRegistrationEnabled() {
        return read(KEY_REGISTRATION_ENABLED);
    }

    public boolean isLoginGuardEnabled() {
        return read(KEY_LOGIN_GUARD_ENABLED);
    }

    @Transactional(readOnly = true)
    public SecuritySettingsView current() {
        return new SecuritySettingsView(
                isRegistrationEnabled(),
                isLoginGuardEnabled(),
                LoginAttemptGuard.MAX_ATTEMPTS,
                (int) LoginAttemptGuard.LOCK_DURATION.toMinutes());
    }

    /**
     * 局部更新：只改传了值的字段，{@code null} 表示保持原样。
     * 这样前端只提交改动项也没问题，不必回传完整表单。
     */
    @Transactional
    public SecuritySettingsView update(Long adminAccountId, UpdateSecuritySettingsRequest request) {
        if (request.registrationEnabled() != null) {
            write(KEY_REGISTRATION_ENABLED, request.registrationEnabled(), adminAccountId);
        }
        if (request.loginGuardEnabled() != null) {
            write(KEY_LOGIN_GUARD_ENABLED, request.loginGuardEnabled(), adminAccountId);
        }
        return current();
    }

    private boolean read(String key) {
        Boolean cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        boolean value = repository.findById(key).map(AppSetting::asBoolean).orElse(true);
        cache.put(key, value);
        return value;
    }

    private void write(String key, boolean value, Long adminAccountId) {
        AppSetting setting = repository.findById(key).orElseGet(() -> {
            AppSetting created = new AppSetting();
            created.setSettingKey(key);
            return created;
        });
        boolean previous = setting.getSettingValue() == null || setting.asBoolean();
        setting.setBoolean(value);
        setting.setUpdatedAt(LocalDateTime.now());
        setting.setUpdatedBy(adminAccountId);
        repository.save(setting);
        cache.put(key, value);
        log.info("开关变更 key={} {} -> {} 操作人={}", key, previous, value, adminAccountId);
    }
}
