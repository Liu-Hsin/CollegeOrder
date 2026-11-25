package com.collegeorder.catalog.dto;

import com.collegeorder.catalog.Dish;

public record DishView(
        Long id,
        Long shopId,
        Long categoryId,
        String name,
        String description,
        String image,
        java.math.BigDecimal price,
        int stock,
        String status,
        int salesCount,
        boolean available) {

    public static DishView from(Dish dish) {
        return new DishView(
                dish.getId(),
                dish.getShopId(),
                dish.getCategoryId(),
                dish.getName(),
                dish.getDescription(),
                dish.getImage(),
                dish.getPrice(),
                dish.getStock(),
                dish.getStatus().name(),
                dish.getSalesCount(),
                dish.isAvailable());
    }
}
