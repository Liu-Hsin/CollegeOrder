package com.collegeorder.settings;

import com.collegeorder.common.ApiResponse;
import com.collegeorder.security.AuthContext;
import com.collegeorder.settings.dto.SecuritySettingsView;
import com.collegeorder.settings.dto.UpdateSecuritySettingsRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端「系统管理」页面的开关接口。
 *
 * <p>路径挂在 {@code /api/admin/**} 下，由 SecurityConfig 统一要求 ADMIN 角色，
 * 这里不再重复判断。
 */
@RestController
@RequestMapping("/api/admin/settings")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final AppSettingService appSettingService;

    @GetMapping
    public ApiResponse<SecuritySettingsView> current() {
        return ApiResponse.ok(appSettingService.current());
    }

    @PutMapping
    public ApiResponse<SecuritySettingsView> update(@RequestBody UpdateSecuritySettingsRequest request) {
        return ApiResponse.ok(appSettingService.update(AuthContext.currentAccountId(), request));
    }
}
