package com.collegeorder.account;

import com.collegeorder.account.dto.AccountView;
import com.collegeorder.account.dto.ChangePasswordRequest;
import com.collegeorder.account.dto.TeacherApplicationRequest;
import com.collegeorder.account.dto.UpdateProfileRequest;
import com.collegeorder.common.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号资料维护。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public AccountView getProfile(Long accountId) {
        return AccountView.from(requireAccount(accountId));
    }

    @Transactional
    public AccountView updateProfile(Long accountId, UpdateProfileRequest request) {
        Account account = requireAccount(accountId);
        account.setNickname(request.nickname().trim());
        account.setPhone(blankToNull(request.phone()));
        account.setEmail(blankToNull(request.email()));
        accountRepository.save(account);
        return AccountView.from(account);
    }

    @Transactional
    public AccountView applyTeacher(Long accountId, TeacherApplicationRequest request) {
        Account account = requireAccount(accountId);
        if (account.getRole() == AccountRole.TEACHER || account.getTeacherStatus() == TeacherReviewStatus.APPROVED) {
            throw BizException.business("该账号已通过教师认证");
        }
        if (account.getRole() != AccountRole.STUDENT) {
            throw BizException.forbidden("只有学生账号可以申请教师认证");
        }
        if (account.getTeacherStatus() == TeacherReviewStatus.PENDING) {
            throw BizException.business("认证申请审核中，请耐心等待");
        }
        account.setRealName(request.realName().trim());
        account.setStaffNo(request.staffNo().trim());
        account.setDepartment(request.department().trim());
        account.setTeacherStatus(TeacherReviewStatus.PENDING);
        account.setTeacherReviewedAt(null);
        account.setTeacherReviewNote(null);
        accountRepository.save(account);
        log.info("提交教师认证申请 accountId={} username={}", accountId, account.getUsername());
        return AccountView.from(account);
    }

    @Transactional
    public void changePassword(Long accountId, ChangePasswordRequest request) {
        Account account = requireAccount(accountId);
        if (!passwordEncoder.matches(request.oldPassword(), account.getPasswordHash())) {
            throw BizException.badRequest("原密码不正确");
        }
        if (passwordEncoder.matches(request.newPassword(), account.getPasswordHash())) {
            throw BizException.badRequest("新密码不能与原密码相同");
        }
        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        accountRepository.save(account);
    }

    private Account requireAccount(Long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> BizException.notFound("账号不存在"));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
