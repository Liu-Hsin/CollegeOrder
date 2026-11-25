package com.collegeorder.order.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 商家经营看板。营业额口径：已支付且未退款的订单（PAID / ACCEPTED / READY / COMPLETED）。
 */
public record MerchantStatsView(
        int days,
        BigDecimal revenue,
        long orderCount,
        BigDecimal avgTicket,
        BigDecimal prevRevenue,
        long prevOrderCount,
        /** 与上一等长周期相比的增幅百分比；上一周期无营业额时为 null。 */
        BigDecimal revenueTrend,
        int lowStockThreshold,
        PendingCounts pending,
        List<TopDish> topDishes,
        List<HourlyPoint> hourly,
        List<LowStock> lowStock) {

    public record TopDish(String name, long quantity, BigDecimal amount) {
    }

    public record HourlyPoint(int hour, long orders, BigDecimal amount) {
    }

    public record LowStock(Long dishId, String name, int stock) {
    }

    public record PendingCounts(long paid, long accepted, long ready) {
    }
}
