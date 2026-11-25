package com.collegeorder.order;

import java.util.EnumSet;
import java.util.Set;

/**
 * 订单状态机。
 *
 * <pre>
 * 待支付 ──支付──> 待接单 ──商家接单──> 制作中 ──出餐──> 待取餐 ──取餐──> 已完成
 *    │                │                    │
 *    └──取消──> 已取消  └──用户取消/拒单──> 已退款
 * </pre>
 *
 * 只有图中存在的边才允许跃迁，其余一律拒绝。
 */
public enum OrderStatus {

    PENDING_PAYMENT("待支付"),
    PAID("待接单"),
    ACCEPTED("制作中"),
    READY("待取餐"),
    COMPLETED("已完成"),
    CANCELLED("已取消"),
    REFUNDED("已退款");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == REFUNDED;
    }

    public Set<OrderStatus> allowedNext() {
        return switch (this) {
            case PENDING_PAYMENT -> EnumSet.of(PAID, CANCELLED);
            case PAID -> EnumSet.of(ACCEPTED, REFUNDED);
            case ACCEPTED -> EnumSet.of(READY, REFUNDED);
            case READY -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED, REFUNDED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canTransitionTo(OrderStatus target) {
        return allowedNext().contains(target);
    }
}
