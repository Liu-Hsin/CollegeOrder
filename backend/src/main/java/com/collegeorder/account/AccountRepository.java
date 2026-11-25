package com.collegeorder.account;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AccountRepository extends JpaRepository<Account, Long>, JpaSpecificationExecutor<Account> {

    Optional<Account> findByUsername(String username);

    /** 微信静默登录：按 openid 找回账号 */
    Optional<Account> findByOpenid(String openid);

    boolean existsByUsername(String username);

    /** 按教师认证状态分页查询（管理端审核列表） */
    Page<Account> findByTeacherStatus(TeacherReviewStatus teacherStatus, Pageable pageable);
}
