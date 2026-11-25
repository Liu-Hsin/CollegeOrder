package com.collegeorder.account;

/**
 * 账号角色。学生与教师共用「点餐用户」能力，商家与管理员各自独立后台。
 */
public enum AccountRole {
    STUDENT,
    TEACHER,
    MERCHANT,
    ADMIN;

    public boolean isCustomer() {
        return this == STUDENT || this == TEACHER;
    }
}
