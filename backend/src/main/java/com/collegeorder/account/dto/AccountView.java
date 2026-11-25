package com.collegeorder.account.dto;

import com.collegeorder.account.Account;
import java.time.LocalDateTime;

/**
 * 对外暴露的账号视图，绝不包含密码哈希。
 */
public record AccountView(
        Long id,
        String username,
        String nickname,
        String phone,
        String email,
        String role,
        String status,
        /** 教师认证状态 NONE/PENDING/APPROVED/REJECTED */
        String teacherStatus,
        /** 工号（教师认证材料） */
        String staffNo,
        /** 所属部门（教师认证材料） */
        String department,
        /** 真实姓名（教师认证材料） */
        String realName,
        /** 审核时间 */
        LocalDateTime teacherReviewedAt,
        /** 审核备注 / 驳回原因 */
        String teacherReviewNote,
        /** 注册时间（列表排序与展示用） */
        LocalDateTime createdAt) {

    public static AccountView from(Account account) {
        return new AccountView(
                account.getId(),
                account.getUsername(),
                account.getNickname(),
                account.getPhone(),
                account.getEmail(),
                account.getRole().name(),
                account.getStatus().name(),
                account.getTeacherStatus().name(),
                account.getStaffNo(),
                account.getDepartment(),
                account.getRealName(),
                account.getTeacherReviewedAt(),
                account.getTeacherReviewNote(),
                account.getCreatedAt());
    }
}
