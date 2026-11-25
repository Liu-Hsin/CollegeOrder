package com.collegeorder.order;

import com.collegeorder.common.ApiResponse;
import com.collegeorder.common.PageResult;
import com.collegeorder.order.dto.CancelRequest;
import com.collegeorder.order.dto.CreateOrderRequest;
import com.collegeorder.order.dto.OrderView;
import com.collegeorder.security.AuthContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生 / 教师端订单接口。
 */
@RestController
@RequestMapping("/api/user/orders")
@RequiredArgsConstructor
public class UserOrderController {

    private final OrderService orderService;

    @PostMapping
    public ApiResponse<OrderView> create(@Valid @RequestBody CreateOrderRequest request) {
        return ApiResponse.ok(orderService.create(
                AuthContext.currentAccountId(), AuthContext.currentRole(), request));
    }

    @GetMapping
    public ApiResponse<PageResult<OrderView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(orderService.listMyOrders(AuthContext.currentAccountId(), page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderView> detail(@PathVariable Long id) {
        return ApiResponse.ok(orderService.getMyOrder(AuthContext.currentAccountId(), id));
    }

    @PostMapping("/{id}/pay")
    public ApiResponse<OrderView> pay(@PathVariable Long id) {
        return ApiResponse.ok(orderService.pay(AuthContext.currentAccountId(), id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderView> cancel(@PathVariable Long id,
                                         @RequestBody(required = false) CancelRequest request) {
        String reason = request == null ? null : request.reason();
        return ApiResponse.ok(orderService.cancelByCustomer(AuthContext.currentAccountId(), id, reason));
    }
}
