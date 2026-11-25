package com.collegeorder.account;

import com.collegeorder.account.dto.AccountView;
import com.collegeorder.account.dto.AddressRequest;
import com.collegeorder.account.dto.AddressView;
import com.collegeorder.account.dto.ChangePasswordRequest;
import com.collegeorder.account.dto.TeacherApplicationRequest;
import com.collegeorder.account.dto.UpdateProfileRequest;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.security.AuthContext;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生 / 教师端：个人信息与地址簿。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final AccountService accountService;
    private final AddressService addressService;

    @GetMapping("/profile")
    public ApiResponse<AccountView> profile() {
        return ApiResponse.ok(accountService.getProfile(AuthContext.currentAccountId()));
    }

    @PutMapping("/profile")
    public ApiResponse<AccountView> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok(accountService.updateProfile(AuthContext.currentAccountId(), request));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        accountService.changePassword(AuthContext.currentAccountId(), request);
        return ApiResponse.ok();
    }

    /**
     * 提交 / 重新提交教师身份认证申请。审核通过前账号按学生权限使用。
     */
    @PostMapping("/teacher-application")
    public ApiResponse<AccountView> applyTeacher(@Valid @RequestBody TeacherApplicationRequest request) {
        return ApiResponse.ok(accountService.applyTeacher(AuthContext.currentAccountId(), request));
    }

    @GetMapping("/addresses")
    public ApiResponse<List<AddressView>> addresses() {
        return ApiResponse.ok(addressService.list(AuthContext.currentAccountId()));
    }

    @PostMapping("/addresses")
    public ApiResponse<AddressView> createAddress(@Valid @RequestBody AddressRequest request) {
        return ApiResponse.ok(addressService.create(AuthContext.currentAccountId(), request));
    }

    @PutMapping("/addresses/{id}")
    public ApiResponse<AddressView> updateAddress(@PathVariable Long id,
                                                  @Valid @RequestBody AddressRequest request) {
        return ApiResponse.ok(addressService.update(AuthContext.currentAccountId(), id, request));
    }

    @DeleteMapping("/addresses/{id}")
    public ApiResponse<Void> deleteAddress(@PathVariable Long id) {
        addressService.delete(AuthContext.currentAccountId(), id);
        return ApiResponse.ok();
    }

    @PutMapping("/addresses/{id}/default")
    public ApiResponse<AddressView> setDefaultAddress(@PathVariable Long id) {
        return ApiResponse.ok(addressService.setDefault(AuthContext.currentAccountId(), id));
    }
}
