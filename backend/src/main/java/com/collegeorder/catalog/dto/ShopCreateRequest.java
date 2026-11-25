package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 商家开店申请。提交后进入 PENDING，需管理员审核。
 */
public record ShopCreateRequest(
        @NotNull(message = "所属餐厅不能为空") Long restaurantId,

        @NotBlank(message = "店铺名称不能为空")
        @Size(max = 50, message = "店铺名称不能超过 50 字")
        String name,

        @Size(max = 255, message = "店铺简介不能超过 255 字")
        String description,

        @Size(max = 255, message = "Logo 地址不能超过 255 字")
        String logo,

        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "联系电话格式不正确")
        String phone,

        @Size(max = 50, message = "营业时间不能超过 50 字")
        @Pattern(regexp = "^$|^\\d{1,2}:\\d{2}\\s*-\\s*\\d{1,2}:\\d{2}$",
                message = "营业时间格式应为 07:00-21:00")
        String businessHours,

        /** 是否按营业时间自动开关店，不传按开启处理。 */
        Boolean autoSchedule) {
}
