package com.collegeorder.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @NotBlank(message = "收件人不能为空")
        @Size(max = 50, message = "收件人不能超过 50 字")
        String contactName,

        @NotBlank(message = "联系电话不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String contactPhone,

        @NotBlank(message = "区域不能为空")
        @Size(max = 50, message = "区域不能超过 50 字")
        String area,

        @NotBlank(message = "楼栋不能为空")
        @Size(max = 50, message = "楼栋不能超过 50 字")
        String building,

        @NotBlank(message = "房间号不能为空")
        @Size(max = 50, message = "房间号不能超过 50 字")
        String room,

        boolean defaultAddress) {
}
