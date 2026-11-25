package com.collegeorder.catalog.dto;

import java.util.List;

/**
 * 店铺菜单：店铺信息 + 分类 + 餐品，一次请求返回，减少前端往返。
 */
public record MenuView(
        ShopView shop,
        List<CategoryView> categories,
        List<DishView> dishes) {

    public record CategoryView(Long id, String name, int sortOrder) {
    }
}
