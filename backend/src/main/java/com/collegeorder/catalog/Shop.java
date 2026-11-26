package com.collegeorder.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 店铺（档口）。商家运营，挂在餐厅之下，需管理员审核并上架后才对学生可见。
 */
@Getter
@Setter
@Entity
@Table(name = "shop")
public class Shop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restaurant_id", nullable = false)
    private Long restaurantId;

    @Column(name = "merchant_id", nullable = false, unique = true)
    private Long merchantId;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(length = 255)
    private String description;

    @Column(length = 255)
    private String logo;

    @Column(length = 20)
    private String phone;

    @Column(name = "business_hours", length = 50)
    private String businessHours;

    /** 是否按 businessHours 自动开关店；关闭后只认商家手动切换。 */
    @Column(name = "auto_schedule", nullable = false)
    private boolean autoSchedule = true;

    /** 支付成功后是否自动接单，省掉商家手动点一次。 */
    @Column(name = "auto_accept", nullable = false)
    private boolean autoAccept = false;

    /**
     * 支付成功后多久仍未接单就自动取消并退款（分钟）。0 表示不自动取消。
     *
     * <p>做成店铺级配置而不是全局统一：出餐快的档口 10 分钟就够，备餐慢的店
     * 统一值只会造成误取消。
     */
    @Column(name = "accept_timeout_minutes", nullable = false)
    private int acceptTimeoutMinutes = 15;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShopStatus status = ShopStatus.CLOSED;

    @Enumerated(EnumType.STRING)
    @Column(name = "audit_status", nullable = false, length = 20)
    private ShopAuditStatus auditStatus = ShopAuditStatus.PENDING;

    @Column(name = "audit_remark", length = 255)
    private String auditRemark;

    @Column(name = "on_shelf", nullable = false)
    private boolean onShelf;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 学生端是否可见并可下单：审核通过 + 已上架 + 正在营业。
     */
    public boolean isOrderable() {
        return auditStatus == ShopAuditStatus.APPROVED && onShelf && status == ShopStatus.OPEN;
    }
}
