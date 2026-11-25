package com.collegeorder.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 自助注册仅限学生与教师；商家账号由管理员开通。
 */
public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 50, message = "用户名长度需在 3-50 之间")
        @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度需在 6-64 之间")
        String password,

        @NotBlank(message = "昵称不能为空")
        @Size(max = 50, message = "昵称不能超过 50 字")
        String nickname,

        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String phone,

        @Email(message = "邮箱格式不正确")
        String email,

        @NotBlank(message = "角色不能为空")
        String role,

        /** 教师认证：真实姓名（选教师时必填） */
        @Size(max = 50, message = "真实姓名不能超过 50 字")
        String realName,

        /** 教师认证：工号（选教师时必填） */
        @Size(max = 50, message = "工号不能超过 50 字")
        String staffNo,

        /** 教师认证：所属部门（选教师时必填） */
        @Size(max = 100, message = "所属部门不能超过 100 字")
        String department) {
}
