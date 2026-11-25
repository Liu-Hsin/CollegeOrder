package com.collegeorder.catalog.dto;

import com.collegeorder.catalog.Restaurant;

public record RestaurantView(
        Long id,
        String name,
        String location,
        String description,
        String image,
        String status,
        int sortOrder,
        boolean teacherOnly) {

    public static RestaurantView from(Restaurant restaurant) {
        return new RestaurantView(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getLocation(),
                restaurant.getDescription(),
                restaurant.getImage(),
                restaurant.getStatus().name(),
                restaurant.getSortOrder(),
                restaurant.isTeacherOnly());
    }
}
