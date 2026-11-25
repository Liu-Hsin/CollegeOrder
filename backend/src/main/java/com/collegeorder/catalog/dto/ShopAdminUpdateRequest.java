package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 管理员修改店铺资料。核心场景是**改归属餐厅**（档口挂错餐厅时纠正）——只有管理员能改归属。
 */
public record ShopAdminUpdateRequest(
        /** 所属餐厅，必须是已存在的餐厅 */
        @NotNull(message = "所属餐厅不能为空")
        Long restaurantId,

        @Size(max = 50, message = "店铺名称不能超过 50 字")
        String name,

        @Size(max = 255, message = "简介不能超过 255 字")
        String description) {
}
