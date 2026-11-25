package com.collegeorder.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 教师身份申请（注册时或驳回后重新提交）。
 * 三项都是审核依据，缺一不可。
 */
public record TeacherApplicationRequest(
        @NotBlank(message = "真实姓名不能为空")
        @Size(max = 50, message = "真实姓名不能超过 50 字")
        String realName,

        @NotBlank(message = "工号不能为空")
        @Size(max = 50, message = "工号不能超过 50 字")
        String staffNo,

        @NotBlank(message = "所属部门不能为空")
        @Size(max = 100, message = "所属部门不能超过 100 字")
        String department) {
}
