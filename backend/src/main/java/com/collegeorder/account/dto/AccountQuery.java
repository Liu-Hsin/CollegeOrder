package com.collegeorder.account.dto;

import com.collegeorder.account.AccountRole;
import com.collegeorder.account.AccountStatus;
import com.collegeorder.account.TeacherReviewStatus;
import com.collegeorder.common.BizException;
import java.util.Locale;

/**
 * 管理员账号列表的查询条件。
 *
 * @param keyword 关键词，匹配用户名 / 昵称 / 手机号，为空表示不过滤
 * @param role 角色过滤，为空表示全部
 * @param status 账号状态过滤，为空表示全部
 * @param teacherStatus 教师认证状态过滤，为空表示全部
 * @param sort 排序字段，只接受白名单里的列（见 AdminAccountService.SORTABLE_COLUMNS）
 * @param order 排序方向 asc / desc
 */
public record AccountQuery(
        String keyword,
        String role,
        String status,
        String teacherStatus,
        String sort,
        String order) {

    /** 空串按"不过滤"处理。 */
    public String keywordOrNull() {
        return blankToNull(keyword);
    }

    public AccountRole roleOrNull() {
        return parseEnum(AccountRole.class, role, "角色只能是 STUDENT / TEACHER / MERCHANT / ADMIN");
    }

    public AccountStatus statusOrNull() {
        return parseEnum(AccountStatus.class, status, "账号状态只能是 ACTIVE 或 DISABLED");
    }

    public TeacherReviewStatus teacherStatusOrNull() {
        return parseEnum(TeacherReviewStatus.class, teacherStatus,
                "认证状态只能是 NONE / PENDING / APPROVED / REJECTED");
    }

    public boolean ascending() {
        return order == null || order.trim().toLowerCase(Locale.ROOT).startsWith("asc");
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String message) {
        String trimmed = blankToNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, trimmed.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw BizException.badRequest(message);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
