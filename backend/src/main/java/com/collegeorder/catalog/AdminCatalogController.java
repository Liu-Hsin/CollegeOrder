package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.AuditRequest;
import com.collegeorder.catalog.dto.RestaurantRequest;
import com.collegeorder.catalog.dto.RestaurantView;
import com.collegeorder.catalog.dto.ShelfRequest;
import com.collegeorder.catalog.dto.ShopAdminUpdateRequest;
import com.collegeorder.catalog.dto.ShopQuery;
import com.collegeorder.catalog.dto.ShopView;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.common.PageResult;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员端：餐厅与店铺治理。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminCatalogController {

    private final AdminCatalogService adminCatalogService;

    @GetMapping("/restaurants")
    public ApiResponse<List<RestaurantView>> restaurants() {
        return ApiResponse.ok(adminCatalogService.listRestaurants());
    }

    @PostMapping("/restaurants")
    public ApiResponse<RestaurantView> createRestaurant(@Valid @RequestBody RestaurantRequest request) {
        return ApiResponse.ok(adminCatalogService.createRestaurant(request));
    }

    @PutMapping("/restaurants/{id}")
    public ApiResponse<RestaurantView> updateRestaurant(@PathVariable Long id,
                                                        @Valid @RequestBody RestaurantRequest request) {
        return ApiResponse.ok(adminCatalogService.updateRestaurant(id, request));
    }

    @DeleteMapping("/restaurants/{id}")
    public ApiResponse<Void> deleteRestaurant(@PathVariable Long id) {
        adminCatalogService.deleteRestaurant(id);
        return ApiResponse.ok();
    }

    @GetMapping("/shops")
    public ApiResponse<PageResult<ShopView>> shops(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String auditStatus,
            @RequestParam(required = false) Long restaurantId,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        ShopQuery query = new ShopQuery(keyword, auditStatus, restaurantId, sort, order);
        return ApiResponse.ok(adminCatalogService.listShops(query, page, size));
    }

    /**
     * 管理员修改店铺资料，主要是改归属餐厅。
     */
    @PutMapping("/shops/{id}")
    public ApiResponse<ShopView> updateShop(@PathVariable Long id,
                                             @Valid @RequestBody ShopAdminUpdateRequest request) {
        return ApiResponse.ok(adminCatalogService.updateShop(id, request));
    }

    @PostMapping("/shops/{id}/audit")
    public ApiResponse<ShopView> audit(@PathVariable Long id, @Valid @RequestBody AuditRequest request) {
        return ApiResponse.ok(adminCatalogService.auditShop(id, request));
    }

    @PutMapping("/shops/{id}/shelf")
    public ApiResponse<ShopView> shelf(@PathVariable Long id, @Valid @RequestBody ShelfRequest request) {
        return ApiResponse.ok(adminCatalogService.setShelf(id, Boolean.TRUE.equals(request.onShelf())));
    }
}
