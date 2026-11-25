package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.MenuView;
import com.collegeorder.catalog.dto.RestaurantView;
import com.collegeorder.catalog.dto.ShopView;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.security.AuthContext;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开目录接口，无需登录即可浏览。
 */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicCatalogController {

    private final CatalogService catalogService;

    @GetMapping("/restaurants")
    public ApiResponse<List<RestaurantView>> restaurants() {
        // 公开接口：带了令牌就按角色过滤教师专用餐厅，匿名按学生口径
        return ApiResponse.ok(catalogService.listRestaurants(AuthContext.roleOrNull()));
    }

    @GetMapping("/shops")
    public ApiResponse<List<ShopView>> shops(@RequestParam(required = false) Long restaurantId) {
        return ApiResponse.ok(catalogService.listShops(restaurantId, AuthContext.roleOrNull()));
    }

    @GetMapping("/shops/{shopId}/menu")
    public ApiResponse<MenuView> menu(@PathVariable Long shopId) {
        return ApiResponse.ok(catalogService.getMenu(shopId, AuthContext.roleOrNull()));
    }
}
