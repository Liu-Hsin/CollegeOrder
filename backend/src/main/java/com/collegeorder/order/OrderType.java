package com.collegeorder.order;

/**
 * 取餐方式。校园场景以自提为主，也允许配送到宿舍。
 */
public enum OrderType {
    PICKUP("到店自提"),
    DELIVERY("配送至宿舍");

    private final String label;

    OrderType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
