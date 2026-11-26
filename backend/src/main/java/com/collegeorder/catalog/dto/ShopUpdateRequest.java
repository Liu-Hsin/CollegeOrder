package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ShopUpdateRequest(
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

        /** 是否按营业时间自动开关店；不传保持原值。 */
        Boolean autoSchedule,

        /** 是否支付后自动接单；不传保持原值。 */
        Boolean autoAccept,

        /**
         * 支付后未接单自动退款的时长（分钟）。0 表示不自动取消；正数最小 5 分钟。
         * 不传保持原值。
         */
        @Min(value = 0, message = "自动取消时长不能为负数")
        @Max(value = 180, message = "自动取消时长不能超过 180 分钟")
        Integer acceptTimeoutMinutes) {

    /**
     * 时长只能是 0（不自动取消）或不小于 5 分钟——低于 5 分钟商家连看一眼的机会都没有，
     * 正常接单节奏下必然误取消。
     */
    public boolean isValidAcceptTimeout() {
        return acceptTimeoutMinutes == null
                || acceptTimeoutMinutes == 0
                || acceptTimeoutMinutes >= 5;
    }
}
