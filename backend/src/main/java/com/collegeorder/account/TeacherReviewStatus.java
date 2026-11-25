package com.collegeorder.account;

/**
 * 教师认证状态。
 *
 * <p>注册时选择教师身份不会立即获得教师权限，而是进入 PENDING，
 * 由管理员审核通过后账号角色才升级为 TEACHER。
 */
public enum TeacherReviewStatus {
    /** 未申请教师身份 */
    NONE,
    /** 已提交申请，审核中 */
    PENDING,
    /** 审核通过，账号角色已升级为教师 */
    APPROVED,
    /** 审核驳回，用户可修改信息后重新申请 */
    REJECTED
}
