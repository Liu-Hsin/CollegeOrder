package com.collegeorder.order;

import com.collegeorder.common.ApiResponse;
import com.collegeorder.common.PageResult;
import com.collegeorder.order.dto.CancelRequest;
import com.collegeorder.order.dto.OrderView;
import com.collegeorder.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家端订单接口：接单、拒单、出餐、完成。
 */
@RestController
@RequestMapping("/api/merchant/orders")
@RequiredArgsConstructor
public class MerchantOrderController {

    private final OrderService orderService;

    @GetMapping
    public ApiResponse<PageResult<OrderView>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(
                orderService.listShopOrders(AuthContext.currentAccountId(), status, page, size));
    }

    @PostMapping("/{id}/accept")
    public ApiResponse<OrderView> accept(@PathVariable Long id) {
        return ApiResponse.ok(orderService.accept(AuthContext.currentAccountId(), id));
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<OrderView> reject(@PathVariable Long id,
                                         @RequestBody(required = false) CancelRequest request) {
        String reason = request == null ? null : request.reason();
        return ApiResponse.ok(orderService.reject(AuthContext.currentAccountId(), id, reason));
    }

    @PostMapping("/{id}/ready")
    public ApiResponse<OrderView> ready(@PathVariable Long id) {
        return ApiResponse.ok(orderService.markReady(AuthContext.currentAccountId(), id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<OrderView> complete(@PathVariable Long id) {
        return ApiResponse.ok(orderService.complete(AuthContext.currentAccountId(), id));
    }
}
