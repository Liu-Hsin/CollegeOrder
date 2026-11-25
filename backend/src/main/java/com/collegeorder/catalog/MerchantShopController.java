package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.ShopCreateRequest;
import com.collegeorder.catalog.dto.ShopUpdateRequest;
import com.collegeorder.catalog.dto.ShopView;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.security.AuthContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家端店铺接口。
 */
@RestController
@RequestMapping("/api/merchant/shop")
@RequiredArgsConstructor
public class MerchantShopController {

    private final MerchantShopService merchantShopService;

    @GetMapping
    public ApiResponse<ShopView> myShop() {
        return ApiResponse.ok(merchantShopService.findMyShop(AuthContext.currentAccountId()).orElse(null));
    }

    @PostMapping
    public ApiResponse<ShopView> create(@Valid @RequestBody ShopCreateRequest request) {
        return ApiResponse.ok(merchantShopService.createShop(AuthContext.currentAccountId(), request));
    }

    @PutMapping
    public ApiResponse<ShopView> update(@Valid @RequestBody ShopUpdateRequest request) {
        return ApiResponse.ok(merchantShopService.updateShop(AuthContext.currentAccountId(), request));
    }

    @PutMapping("/status")
    public ApiResponse<ShopView> changeStatus(@Valid @RequestBody StatusRequest request) {
        return ApiResponse.ok(
                merchantShopService.changeStatus(AuthContext.currentAccountId(), request.status()));
    }

    public record StatusRequest(@NotBlank(message = "状态不能为空") String status) {
    }
}
