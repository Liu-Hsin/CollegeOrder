package com.collegeorder.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 订单主表。表名用 orders 规避 MySQL 保留字。
 */
@Getter
@Setter
@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", nullable = false, unique = true, length = 32)
    private String orderNo;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 20)
    private OrderType orderType = OrderType.PICKUP;

    @Column(name = "address_snapshot", length = 255)
    private String addressSnapshot;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    /**
     * 教师优惠金额。total_amount 表示实付，原价 = total_amount + discount_amount。
     */
    @Column(name = "discount_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;

    @Column(length = 255)
    private String remark;

    @Column(name = "pickup_code", length = 8)
    private String pickupCode;

    /**
     * 预约取餐时间，仅教师可设；为空表示 ASAP 尽快出餐。
     */
    @Column(name = "expected_pickup_at")
    private LocalDateTime expectedPickupAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "ready_at")
    private LocalDateTime readyAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    /**
     * 乐观锁版本号。
     *
     * <p>订单状态跃迁是「读 → 判 → 写」，两个人同时点「取消」或「支付」时，
     * 没有版本号会互相覆盖（表现为库存被回补两次）。JPA 写回时会带上
     * {@code WHERE version = ?}，冲突方由 GlobalExceptionHandler 翻译成 409。
     */
    @Version
    @Column(nullable = false)
    private Long version;

    /**
     * 推进到下一状态。非法跃迁由调用方先用 canTransitionTo 拦截，这里做最后一道防线。
     */
    public void transitionTo(OrderStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateException("订单状态不允许从 " + status + " 跃迁到 " + target);
        }
        this.status = target;
        LocalDateTime now = LocalDateTime.now();
        switch (target) {
            case PAID -> this.paidAt = now;
            case ACCEPTED -> this.acceptedAt = now;
            case READY -> this.readyAt = now;
            case COMPLETED -> this.completedAt = now;
            case CANCELLED -> this.cancelledAt = now;
            case REFUNDED -> this.cancelledAt = now;
            default -> {
            }
        }
    }
}
