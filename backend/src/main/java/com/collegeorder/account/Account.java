package com.collegeorder.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 统一账号：学生、教师、商家、管理员共用一张表，靠 role 区分。
 */
@Getter
@Setter
@Entity
@Table(name = "account")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    /**
     * 微信小程序 openid，静默登录的账号标识。
     *
     * <p>密码账号为 null；微信自动建的账号此列有值，且 passwordHash 存的是一个
     * 随机串的 BCrypt 摘要，任何密码都匹配不上，只能通过微信登录进入。
     */
    @Column(length = 64)
    private String openid;

    @Column(nullable = false, length = 50)
    private String nickname;

    @Column(length = 20)
    private String phone;

    @Column(length = 100)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status = AccountStatus.ACTIVE;

    /**
     * 教师认证状态。注册时选择教师身份进入 PENDING，管理员审核通过后 role 才升级为 TEACHER。
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "teacher_status", nullable = false, length = 20)
    private TeacherReviewStatus teacherStatus = TeacherReviewStatus.NONE;

    /** 工号（教师认证材料） */
    @Column(name = "staff_no", length = 50)
    private String staffNo;

    /** 所属部门（教师认证材料） */
    @Column(length = 100)
    private String department;

    /** 真实姓名（教师认证材料） */
    @Column(name = "real_name", length = 50)
    private String realName;

    /** 审核时间 */
    @Column(name = "teacher_reviewed_at")
    private LocalDateTime teacherReviewedAt;

    /** 审核备注；驳回时这里记录原因，用户端可见 */
    @Column(name = "teacher_review_note", length = 255)
    private String teacherReviewNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
