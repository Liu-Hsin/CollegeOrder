package com.collegeorder.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单视图。包含明细快照与前端可直接使用的状态文案。
 */
public record OrderView(
        Long id,
        String orderNo,
        Long shopId,
        String shopName,
        String orderType,
        String orderTypeLabel,
        String addressSnapshot,
        BigDecimal totalAmount,

        /** 教师优惠金额，0 表示无折扣。原价 = totalAmount + discountAmount。 */
        BigDecimal discountAmount,

        /** 预约取餐时间，仅教师订单非空。 */
        LocalDateTime expectedPickupAt,

        String status,
        String statusLabel,
        String remark,
        String pickupCode,
        LocalDateTime createdAt,
        /** 待支付订单的支付截止时间，过期后由定时任务自动取消；其他状态为 null。 */
        LocalDateTime payDeadline,
        List<ItemView> items) {

    public record ItemView(
            Long dishId,
            String dishName,
            BigDecimal dishPrice,
            int quantity,
            BigDecimal subtotal) {
    }
}
