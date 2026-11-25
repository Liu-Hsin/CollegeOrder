package com.collegeorder.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 下单请求。库存与价格一律以服务端为准，客户端传入的金额不被采信。
 */
public record CreateOrderRequest(
        @NotNull(message = "店铺不能为空") Long shopId,

        // 元素级校验必须写成类型注解 List<@Valid Item>：
        // 把 @Valid 标在 List 字段上在 Jakarta Validation 3.1 已废弃（HV000271）
        @NotEmpty(message = "订单至少包含一件餐品")
        List<@Valid Item> items,

        @NotNull(message = "取餐方式不能为空") String orderType,

        Long addressId,

        String remark,

        /** 预约取餐时间，仅教师可设，取值窗口见 app.order-policy.pickup-*-minutes。 */
        LocalDateTime expectedPickupAt) {

    public record Item(
            @NotNull(message = "餐品不能为空") Long dishId,
            @Min(value = 1, message = "数量至少为 1")
            @Max(value = 99, message = "单件餐品数量不能超过 99")
            int quantity) {
    }
}
