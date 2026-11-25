package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record DishRequest(
        @NotBlank(message = "餐品名称不能为空")
        @Size(max = 100, message = "餐品名称不能超过 100 字")
        String name,

        @Size(max = 255, message = "描述不能超过 255 字")
        String description,

        @Size(max = 255, message = "图片地址不能超过 255 字")
        String image,

        @NotNull(message = "价格不能为空")
        @DecimalMin(value = "0.01", message = "价格必须大于 0")
        BigDecimal price,

        @Min(value = 0, message = "库存不能为负数")
        int stock,

        Long categoryId,

        String status) {
}
