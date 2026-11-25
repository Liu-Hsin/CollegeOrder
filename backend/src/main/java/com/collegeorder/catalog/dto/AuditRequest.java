package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 店铺审核请求。
 */
public record AuditRequest(
        @NotNull(message = "审核结论不能为空") Boolean approved,

        @Size(max = 255, message = "审核备注不能超过 255 字")
        String remark) {
}
