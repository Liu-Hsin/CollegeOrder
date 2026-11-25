package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.CategoryRequest;
import com.collegeorder.catalog.dto.DishRequest;
import com.collegeorder.catalog.dto.DishView;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.security.AuthContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家端餐品与分类接口。
 */
@RestController
@RequestMapping("/api/merchant")
@RequiredArgsConstructor
public class MerchantDishController {

    private final MerchantDishService merchantDishService;

    @GetMapping("/dishes")
    public ApiResponse<List<DishView>> dishes() {
        return ApiResponse.ok(merchantDishService.listDishes(AuthContext.currentAccountId()));
    }

    @PostMapping("/dishes")
    public ApiResponse<DishView> createDish(@Valid @RequestBody DishRequest request) {
        return ApiResponse.ok(merchantDishService.createDish(AuthContext.currentAccountId(), request));
    }

    @PutMapping("/dishes/{id}")
    public ApiResponse<DishView> updateDish(@PathVariable Long id, @Valid @RequestBody DishRequest request) {
        return ApiResponse.ok(merchantDishService.updateDish(AuthContext.currentAccountId(), id, request));
    }

    @PutMapping("/dishes/{id}/stock")
    public ApiResponse<DishView> updateStock(@PathVariable Long id, @Valid @RequestBody StockRequest request) {
        return ApiResponse.ok(
                merchantDishService.updateStock(AuthContext.currentAccountId(), id, request.stock()));
    }

    @PutMapping("/dishes/{id}/status")
    public ApiResponse<DishView> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return ApiResponse.ok(
                merchantDishService.updateStatus(AuthContext.currentAccountId(), id, request.status()));
    }

    @DeleteMapping("/dishes/{id}")
    public ApiResponse<Void> deleteDish(@PathVariable Long id) {
        merchantDishService.deleteDish(AuthContext.currentAccountId(), id);
        return ApiResponse.ok();
    }

    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories() {
        return ApiResponse.ok(merchantDishService.listCategories(AuthContext.currentAccountId()).stream()
                .map(c -> new CategoryView(c.getId(), c.getName(), c.getSortOrder()))
                .toList());
    }

    @PostMapping("/categories")
    public ApiResponse<CategoryView> createCategory(@Valid @RequestBody CategoryRequest request) {
        DishCategory category = merchantDishService.createCategory(AuthContext.currentAccountId(), request);
        return ApiResponse.ok(new CategoryView(category.getId(), category.getName(), category.getSortOrder()));
    }

    @DeleteMapping("/categories/{id}")
    public ApiResponse<Void> deleteCategory(@PathVariable Long id) {
        merchantDishService.deleteCategory(AuthContext.currentAccountId(), id);
        return ApiResponse.ok();
    }

    public record StockRequest(@Min(value = 0, message = "库存不能为负数") int stock) {
    }

    public record StatusRequest(@NotBlank(message = "状态不能为空") String status) {
    }

    public record CategoryView(Long id, String name, int sortOrder) {
    }
}
