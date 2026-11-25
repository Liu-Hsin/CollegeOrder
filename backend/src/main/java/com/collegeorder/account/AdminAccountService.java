package com.collegeorder.account;

import com.collegeorder.account.dto.AccountQuery;
import com.collegeorder.account.dto.AccountView;
import com.collegeorder.account.dto.CreateMerchantRequest;
import com.collegeorder.common.BizException;
import com.collegeorder.common.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员账号治理：查看、开通商家、启用禁用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * 可排序列白名单：前端传列名，后端映射到实体属性。
     * 不做映射的话，sort 参数会直接拼进 SQL（注入风险）。
     */
    private static final Map<String, String> SORTABLE_COLUMNS = Map.of(
            "id", "id",
            "username", "username",
            "nickname", "nickname",
            "role", "role",
            "status", "status",
            "teacherStatus", "teacherStatus",
            "createdAt", "createdAt");

    @Transactional(readOnly = true)
    public PageResult<AccountView> listAccounts(int page, int size, AccountQuery query) {
        Pageable pageable = PageRequest.of(
                Math.max(page - 1, 0),
                Math.min(Math.max(size, 1), 100),
                buildSort(query));

        Page<Account> accounts = accountRepository.findAll(buildSpecification(query), pageable);
        return PageResult.of(accounts, AccountView::from);
    }

    /** 关键词 + 角色 + 状态 + 认证状态的动态条件。 */
    private Specification<Account> buildSpecification(AccountQuery query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            String keyword = query.keywordOrNull();
            if (keyword != null) {
                String like = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), like),
                        cb.like(cb.lower(root.get("nickname")), like),
                        cb.like(root.get("phone"), like)));
            }

            AccountRole role = query.roleOrNull();
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            AccountStatus status = query.statusOrNull();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            TeacherReviewStatus teacherStatus = query.teacherStatusOrNull();
            if (teacherStatus != null) {
                predicates.add(cb.equal(root.get("teacherStatus"), teacherStatus));
            }

            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 排序：只认白名单列名；未指定时按 ID 倒序（最新注册在前）。 */
    private Sort buildSort(AccountQuery query) {
        String requested = query.sort();
        // 注意：Map.of 生成的不可变 Map 用 get(null) 会抛 NPE，必须先判空
        String column = requested == null ? null : SORTABLE_COLUMNS.get(requested);
        if (column == null) {
            return Sort.by(Sort.Direction.DESC, "id");
        }
        return Sort.by(query.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC, column);
    }

    @Transactional
    public AccountView createMerchant(CreateMerchantRequest request) {
        if (accountRepository.existsByUsername(request.username())) {
            throw BizException.conflict("用户名已被占用");
        }
        Account account = new Account();
        account.setUsername(request.username());
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setNickname(request.nickname().trim());
        account.setPhone(blankToNull(request.phone()));
        account.setRole(AccountRole.MERCHANT);
        account.setStatus(AccountStatus.ACTIVE);
        accountRepository.save(account);
        log.info("管理员开通商家账号 accountId={} username={}", account.getId(), account.getUsername());
        return AccountView.from(account);
    }

    @Transactional
    public AccountView changeStatus(Long accountId, String status) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> BizException.notFound("账号不存在"));
        AccountStatus target;
        try {
            target = AccountStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw BizException.badRequest("账号状态只能是 ACTIVE 或 DISABLED");
        }
        if (account.getRole() == AccountRole.ADMIN && target == AccountStatus.DISABLED) {
            throw BizException.forbidden("不允许禁用管理员账号");
        }
        account.setStatus(target);
        accountRepository.save(account);
        return AccountView.from(account);
    }

    @Transactional(readOnly = true)
    public PageResult<AccountView> listTeacherApplications(String status, int page, int size) {
        TeacherReviewStatus filter;
        try {
            filter = status == null || status.isBlank()
                    ? TeacherReviewStatus.PENDING
                    : TeacherReviewStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw BizException.badRequest("认证状态只能是 PENDING / APPROVED / REJECTED / NONE");
        }
        Page<Account> accounts = accountRepository.findByTeacherStatus(
                filter,
                PageRequest.of(Math.max(page - 1, 0), Math.min(Math.max(size, 1), 100),
                        Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(accounts, AccountView::from);
    }

    /**
     * 审核教师认证申请。
     *
     * <p>通过：账号角色升级为 TEACHER。
     * 驳回：角色保持 STUDENT，记录驳回原因，用户可修改信息后重新申请。
     *
     * <p>这里不吊销该账号的刷新令牌——访问令牌里的 role 是签发时的快照，
     * 但令牌本身 30 分钟就会过期并静默换发，用户端提供「刷新身份」入口即可立即生效，
     * 不必把人踢回登录页。
     */
    @Transactional
    public AccountView reviewTeacher(Long accountId, boolean approved, String note) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> BizException.notFound("账号不存在"));
        if (account.getTeacherStatus() != TeacherReviewStatus.PENDING) {
            throw BizException.business("该账号没有待审核的教师认证申请");
        }
        String trimmedNote = note == null ? null : note.trim();
        if (!approved && (trimmedNote == null || trimmedNote.isBlank())) {
            throw BizException.badRequest("驳回时请填写原因，用户会看到这段说明");
        }
        account.setTeacherReviewedAt(LocalDateTime.now());
        account.setTeacherReviewNote(trimmedNote);
        if (approved) {
            account.setTeacherStatus(TeacherReviewStatus.APPROVED);
            account.setRole(AccountRole.TEACHER);
            log.info("教师认证通过 accountId={} username={}", accountId, account.getUsername());
        } else {
            account.setTeacherStatus(TeacherReviewStatus.REJECTED);
            log.info("教师认证驳回 accountId={} username={} note={}", accountId, account.getUsername(), trimmedNote);
        }
        accountRepository.save(account);
        return AccountView.from(account);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
