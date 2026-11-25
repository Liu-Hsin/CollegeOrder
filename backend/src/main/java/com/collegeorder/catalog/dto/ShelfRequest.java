package com.collegeorder.catalog.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 店铺上架 / 下架开关。
 */
public record ShelfRequest(@NotNull(message = "上架状态不能为空") Boolean onShelf) {
}
