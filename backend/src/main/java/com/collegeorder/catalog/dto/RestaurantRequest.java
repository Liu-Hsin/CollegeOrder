package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RestaurantRequest(
        @NotBlank(message = "餐厅名称不能为空")
        @Size(max = 50, message = "餐厅名称不能超过 50 字")
        String name,

        @NotBlank(message = "位置不能为空")
        @Size(max = 100, message = "位置不能超过 100 字")
        String location,

        @Size(max = 255, message = "简介不能超过 255 字")
        String description,

        @Size(max = 255, message = "图片地址不能超过 255 字")
        String image,

        String status,

        @Min(value = 0, message = "排序值不能为负数")
        int sortOrder,

        /** 是否教师专用餐厅。null 表示不修改（编辑时）。 */
        Boolean teacherOnly) {
}
