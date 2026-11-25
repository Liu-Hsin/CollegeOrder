package com.collegeorder.catalog.dto;

import com.collegeorder.catalog.ShopAuditStatus;
import com.collegeorder.common.BizException;
import java.util.Locale;

/**
 * 管理员店铺列表的查询条件。
 *
 * @param keyword 关键词，匹配店铺名 / 简介 / 电话，为空表示不过滤
 * @param auditStatus 审核状态过滤，为空表示全部
 * @param restaurantId 所属餐厅过滤，为空表示全部
 * @param sort 排序字段，只接受白名单里的列
 * @param order 排序方向 asc / desc
 */
public record ShopQuery(
        String keyword,
        String auditStatus,
        Long restaurantId,
        String sort,
        String order) {

    public String keywordOrNull() {
        return blankToNull(keyword);
    }

    public ShopAuditStatus auditStatusOrNull() {
        String trimmed = blankToNull(auditStatus);
        if (trimmed == null) {
            return null;
        }
        try {
            return ShopAuditStatus.valueOf(trimmed.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw BizException.badRequest("审核状态只能是 PENDING / APPROVED / REJECTED");
        }
    }

    public boolean ascending() {
        return order == null || order.trim().toLowerCase(Locale.ROOT).startsWith("asc");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
