package com.collegeorder.catalog.dto;

import com.collegeorder.catalog.Shop;

public record ShopView(
        Long id,
        Long restaurantId,
        String restaurantName,
        String name,
        String description,
        String logo,
        String phone,
        String businessHours,
        boolean autoSchedule,
        /** 支付后是否自动接单 */
        boolean autoAccept,
        /** 支付后未接单自动退款时长（分钟），0 表示不自动取消 */
        int acceptTimeoutMinutes,
        String status,
        String auditStatus,
        String auditRemark,
        boolean onShelf,
        boolean orderable,
        /** 创建时间（列表展示与排序用） */
        java.time.LocalDateTime createdAt) {

    public static ShopView from(Shop shop) {
        return from(shop, null, true);
    }

    public static ShopView from(Shop shop, String restaurantName) {
        return from(shop, restaurantName, true);
    }

    /**
     * @param restaurantOpen 所属餐厅是否营业。餐厅停业时即使档口自身状态正常也不可下单。
     */
    public static ShopView from(Shop shop, String restaurantName, boolean restaurantOpen) {
        return new ShopView(
                shop.getId(),
                shop.getRestaurantId(),
                restaurantName,
                shop.getName(),
                shop.getDescription(),
                shop.getLogo(),
                shop.getPhone(),
                shop.getBusinessHours(),
                shop.isAutoSchedule(),
                shop.isAutoAccept(),
                shop.getAcceptTimeoutMinutes(),
                shop.getStatus().name(),
                shop.getAuditStatus().name(),
                shop.getAuditRemark(),
                shop.isOnShelf(),
                shop.isOrderable() && restaurantOpen,
                shop.getCreatedAt());
    }
}
