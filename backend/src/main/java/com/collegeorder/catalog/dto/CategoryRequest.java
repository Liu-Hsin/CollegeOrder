package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "分类名称不能为空")
        @Size(max = 30, message = "分类名称不能超过 30 字")
        String name,

        @Min(value = 0, message = "排序值不能为负数")
        int sortOrder) {
}
