package com.collegeorder.catalog;

/**
 * 店铺审核状态。新店必须先经管理员审核通过才能上架。
 */
public enum ShopAuditStatus {
    PENDING,
    APPROVED,
    REJECTED
}
