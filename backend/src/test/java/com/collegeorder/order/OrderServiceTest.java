package com.collegeorder.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.collegeorder.account.AccountRole;
import com.collegeorder.account.UserAddressRepository;
import com.collegeorder.catalog.Dish;
import com.collegeorder.catalog.DishRepository;
import com.collegeorder.catalog.DishStatus;
import com.collegeorder.catalog.RestaurantRepository;
import com.collegeorder.catalog.Shop;
import com.collegeorder.catalog.ShopAccessService;
import com.collegeorder.catalog.ShopAuditStatus;
import com.collegeorder.catalog.ShopRepository;
import com.collegeorder.catalog.ShopStatus;
import com.collegeorder.common.BizException;
import com.collegeorder.common.ErrorCode;
import com.collegeorder.common.PageResult;
import com.collegeorder.config.AppProperties;
import com.collegeorder.order.dto.CreateOrderRequest;
import com.collegeorder.order.dto.OrderView;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/**
 * 订单服务的单元测试。
 *
 * <p>仓储层全部 mock：这些用例验证的是「业务规则与并发防护」，
 * 不值得为了跑得快去连 MySQL；真实 SQL（条件更新、库存扣减）由迁移脚本
 * 与冒烟流程覆盖。
 *
 * <p>重点守护三个曾经出过问题的点：不存在的菜品、取消订单双回补库存、
 * 订单列表的 N+1 查询。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private DishRepository dishRepository;

    @Mock
    private ShopRepository shopRepository;

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private UserAddressRepository addressRepository;

    @Mock
    private ShopAccessService shopAccessService;

    private OrderService orderService;

    private final AppProperties appProperties = new AppProperties();

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, orderItemRepository, dishRepository,
                shopRepository, restaurantRepository, addressRepository, shopAccessService, appProperties);
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(100L);
            }
            return saved;
        });
    }

    // ==================== 下单 ====================

    @Test
    @DisplayName("下单：菜品不存在时返回 404 业务异常，而不是 NPE 冒泡成 500")
    void createRejectsUnknownDish() {
        when(shopRepository.findById(1L)).thenReturn(Optional.of(orderableShop()));
        when(restaurantRepository.findById(1L)).thenReturn(Optional.empty());
        // 请求里带了一个查不到的 dishId
        when(dishRepository.findAllById(anyIterable())).thenReturn(List.of());

        CreateOrderRequest request = new CreateOrderRequest(1L,
                List.of(new CreateOrderRequest.Item(999L, 1)),
                "PICKUP", null, null, null);

        BizException ex = assertThrows(BizException.class,
                () -> orderService.create(7L, AccountRole.STUDENT, request));

        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
        verify(dishRepository, never()).deductStock(anyLong(), anyInt());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    @DisplayName("下单：库存不足时整单失败，不落任何订单数据")
    void createFailsWhenStockNotEnough() {
        when(shopRepository.findById(1L)).thenReturn(Optional.of(orderableShop()));
        when(restaurantRepository.findById(1L)).thenReturn(Optional.empty());
        when(dishRepository.findAllById(anyIterable())).thenReturn(List.of(dish(10L, "10.00")));
        // 条件更新影响 0 行 = 库存不足
        when(dishRepository.deductStock(10L, 2)).thenReturn(0);

        CreateOrderRequest request = new CreateOrderRequest(1L,
                List.of(new CreateOrderRequest.Item(10L, 2)),
                "PICKUP", null, null, null);

        BizException ex = assertThrows(BizException.class,
                () -> orderService.create(7L, AccountRole.STUDENT, request));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("库存不足"));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    @DisplayName("下单：教师按配置折扣率计算实付与优惠金额")
    void createAppliesTeacherDiscount() {
        when(shopRepository.findById(1L)).thenReturn(Optional.of(orderableShop()));
        when(restaurantRepository.findById(1L)).thenReturn(Optional.empty());
        when(dishRepository.findAllById(anyIterable())).thenReturn(List.of(dish(10L, "10.00")));
        when(dishRepository.deductStock(10L, 2)).thenReturn(1);

        CreateOrderRequest request = new CreateOrderRequest(1L,
                List.of(new CreateOrderRequest.Item(10L, 2)),
                "PICKUP", null, null, null);

        OrderView view = orderService.create(7L, AccountRole.TEACHER, request);

        // 原价 20.00，九五折 → 优惠 1.00，实付 19.00
        assertEquals(0, new BigDecimal("20.00").compareTo(view.totalAmount().add(view.discountAmount())));
        assertEquals(0, new BigDecimal("1.00").compareTo(view.discountAmount()));
        assertEquals(0, new BigDecimal("19.00").compareTo(view.totalAmount()));
    }

    @Test
    @DisplayName("下单：学生不享受教师折扣")
    void createDoesNotDiscountStudent() {
        when(shopRepository.findById(1L)).thenReturn(Optional.of(orderableShop()));
        when(restaurantRepository.findById(1L)).thenReturn(Optional.empty());
        when(dishRepository.findAllById(anyIterable())).thenReturn(List.of(dish(10L, "10.00")));
        when(dishRepository.deductStock(10L, 2)).thenReturn(1);

        CreateOrderRequest request = new CreateOrderRequest(1L,
                List.of(new CreateOrderRequest.Item(10L, 2)),
                "PICKUP", null, null, null);

        OrderView view = orderService.create(7L, AccountRole.STUDENT, request);

        assertEquals(0, BigDecimal.ZERO.compareTo(view.discountAmount()));
        assertEquals(0, new BigDecimal("20.00").compareTo(view.totalAmount()));
    }

    // ==================== 取消：并发双回补库存的回归测试 ====================

    @Test
    @DisplayName("取消：条件更新没命中（已被别人改过）时不回补库存")
    void cancelDoesNotRestoreStockWhenStatusChanged() {
        Order paid = order(5L, OrderStatus.PAID);
        when(orderRepository.findByIdAndAccountId(5L, 7L)).thenReturn(Optional.of(paid));
        when(orderRepository.cancelIfStatus(eq(5L), eq("PAID"), eq("REFUNDED"), anyString(), any()))
                .thenReturn(0);

        BizException ex = assertThrows(BizException.class,
                () -> orderService.cancelByCustomer(7L, 5L, null));

        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(dishRepository, never()).restoreStock(anyLong(), anyInt());
    }

    @Test
    @DisplayName("取消：条件更新命中时只回补一次库存")
    void cancelRestoresStockOnce() {
        Order paid = order(5L, OrderStatus.PAID);
        when(orderRepository.findByIdAndAccountId(5L, 7L)).thenReturn(Optional.of(paid));
        when(orderRepository.cancelIfStatus(eq(5L), eq("PAID"), eq("REFUNDED"), anyString(), any()))
                .thenReturn(1);
        when(orderRepository.findById(5L)).thenReturn(Optional.of(order(5L, OrderStatus.REFUNDED)));
        when(orderItemRepository.findByOrderIdOrderByIdAsc(5L))
                .thenReturn(List.of(orderItem(5L, 10L, 2)));
        when(shopRepository.findById(1L)).thenReturn(Optional.of(orderableShop()));

        OrderView view = orderService.cancelByCustomer(7L, 5L, "临时有事");

        assertEquals("REFUNDED", view.status());
        verify(dishRepository, times(1)).restoreStock(10L, 2);
    }

    @Test
    @DisplayName("取消：商家已接单的订单不允许顾客自助取消")
    void cancelRejectedAfterMerchantAccepted() {
        when(orderRepository.findByIdAndAccountId(5L, 7L))
                .thenReturn(Optional.of(order(5L, OrderStatus.ACCEPTED)));

        BizException ex = assertThrows(BizException.class,
                () -> orderService.cancelByCustomer(7L, 5L, null));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        verify(orderRepository, never()).cancelIfStatus(anyLong(), anyString(), anyString(), anyString(), any());
        verify(dishRepository, never()).restoreStock(anyLong(), anyInt());
    }

    @Test
    @DisplayName("超时取消：订单已被支付时不回补库存")
    void expiredCancelDoesNotRestoreStockWhenAlreadyPaid() {
        Order pending = order(5L, OrderStatus.PENDING_PAYMENT);
        pending.setCreatedAt(LocalDateTime.now().minusMinutes(30));
        when(orderRepository.findById(5L)).thenReturn(Optional.of(pending));
        when(orderRepository.cancelIfStatus(eq(5L), eq("PENDING_PAYMENT"), eq("CANCELLED"), anyString(), any()))
                .thenReturn(0);

        assertFalse(orderService.cancelExpiredOrder(5L));
        verify(dishRepository, never()).restoreStock(anyLong(), anyInt());
    }

    @Test
    @DisplayName("超时取消：未到期限的订单不动")
    void expiredCancelIgnoresFreshOrder() {
        Order pending = order(5L, OrderStatus.PENDING_PAYMENT);
        pending.setCreatedAt(LocalDateTime.now());
        when(orderRepository.findById(5L)).thenReturn(Optional.of(pending));

        assertFalse(orderService.cancelExpiredOrder(5L));
        verify(orderRepository, never()).cancelIfStatus(anyLong(), anyString(), anyString(), anyString(), any());
    }

    // ==================== 列表：N+1 回归测试 ====================

    @Test
    @DisplayName("订单列表：明细与店铺名各只查一次，不随订单数增长")
    void listOrdersBatchesRelatedQueries() {
        Order first = order(2L, OrderStatus.PAID);
        Order second = order(1L, OrderStatus.COMPLETED);
        Page<Order> page = new PageImpl<>(List.of(first, second), PageRequest.of(0, 10), 2);
        when(orderRepository.findByAccountId(eq(7L), any(Pageable.class))).thenReturn(page);
        when(orderItemRepository.findByOrderIdInOrderByIdAsc(anyCollection()))
                .thenReturn(List.of(orderItem(2L, 10L, 1), orderItem(1L, 11L, 3)));
        when(shopRepository.findAllById(anySet())).thenReturn(List.of(orderableShop()));

        PageResult<OrderView> result = orderService.listMyOrders(7L, 1, 10);

        assertEquals(2, result.items().size());
        assertEquals(2, result.total());
        // 关键是这两条：批量查询各一次，且不再走单条查询
        verify(orderItemRepository, times(1)).findByOrderIdInOrderByIdAsc(anyCollection());
        verify(orderItemRepository, never()).findByOrderIdOrderByIdAsc(anyLong());
        verify(shopRepository, times(1)).findAllById(anySet());
        verify(shopRepository, never()).findById(anyLong());
        // 明细按订单正确归位
        assertEquals(1, result.items().get(0).items().size());
        assertEquals(3, result.items().get(1).items().get(0).quantity());
    }

    // ==================== 自动接单 / 取餐码 / 未接单超时 ====================

    @Test
    @DisplayName("下单不再分配取餐码：号码要等商家接单才生成")
    void createDoesNotAssignPickupCode() {
        when(shopRepository.findById(1L)).thenReturn(Optional.of(orderableShop()));
        when(restaurantRepository.findById(1L)).thenReturn(Optional.empty());
        when(dishRepository.findAllById(anyIterable())).thenReturn(List.of(dish(10L, "10.00")));
        when(dishRepository.deductStock(10L, 1)).thenReturn(1);
        when(orderRepository.existsByOrderNo(anyString())).thenReturn(false);
        when(orderRepository.existsByShopIdAndPickupCodeAndStatusIn(anyLong(), anyString(), anyCollection()))
                .thenReturn(false);
        when(orderItemRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CreateOrderRequest request = new CreateOrderRequest(1L,
                List.of(new CreateOrderRequest.Item(10L, 1)),
                "PICKUP", null, null, null);

        OrderView view = orderService.create(7L, AccountRole.STUDENT, request);

        assertNull(view.pickupCode());
        // 也不应该占用号码
        verify(orderRepository, never())
                .existsByShopIdAndPickupCodeAndStatusIn(anyLong(), anyString(), anyCollection());
    }

    @Test
    @DisplayName("开启自动接单：付款后直接进入 ACCEPTED 并拿到取餐码")
    void payAutoAcceptsWhenShopEnabled() {
        Shop shop = orderableShop();
        shop.setAutoAccept(true);
        Order order = order(1L, OrderStatus.PENDING_PAYMENT);
        order.setPickupCode(null);

        when(orderRepository.findByIdAndAccountId(1L, 7L)).thenReturn(Optional.of(order));
        when(shopRepository.findById(1L)).thenReturn(Optional.of(shop));
        when(orderRepository.existsByShopIdAndPickupCodeAndStatusIn(anyLong(), anyString(), anyCollection()))
                .thenReturn(false);
        when(orderItemRepository.findByOrderIdOrderByIdAsc(1L)).thenReturn(List.of());

        OrderView view = orderService.pay(7L, 1L);

        assertEquals(OrderStatus.ACCEPTED, order.getStatus());
        assertEquals("ACCEPTED", view.status());
        assertNotNull(view.pickupCode());
        assertNotNull(order.getAcceptedAt());
    }

    @Test
    @DisplayName("未开自动接单：付款后停在 PAID，且不向前端下发取餐码")
    void payStopsAtPaidWithoutAutoAccept() {
        Shop shop = orderableShop();
        shop.setAutoAccept(false);
        Order order = order(1L, OrderStatus.PENDING_PAYMENT);
        // 历史订单可能自带码，但未接单时不该暴露
        order.setPickupCode("8888");

        when(orderRepository.findByIdAndAccountId(1L, 7L)).thenReturn(Optional.of(order));
        when(shopRepository.findById(1L)).thenReturn(Optional.of(shop));
        when(orderItemRepository.findByOrderIdOrderByIdAsc(1L)).thenReturn(List.of());

        OrderView view = orderService.pay(7L, 1L);

        assertEquals(OrderStatus.PAID, order.getStatus());
        assertNull(view.pickupCode());
    }

    @Test
    @DisplayName("商家手动接单时才分配取餐码")
    void acceptAssignsPickupCode() {
        Shop shop = orderableShop();
        Order order = order(1L, OrderStatus.PAID);
        order.setPickupCode(null);

        when(shopAccessService.requireShopOf(9L)).thenReturn(shop);
        when(orderRepository.findByIdAndShopId(1L, 1L)).thenReturn(Optional.of(order));
        when(orderRepository.existsByShopIdAndPickupCodeAndStatusIn(anyLong(), anyString(), anyCollection()))
                .thenReturn(false);
        when(orderItemRepository.findByOrderIdOrderByIdAsc(1L)).thenReturn(List.of());

        OrderView view = orderService.accept(9L, 1L);

        assertEquals(OrderStatus.ACCEPTED, order.getStatus());
        assertNotNull(view.pickupCode());
        assertEquals(4, view.pickupCode().length());
    }

    @Test
    @DisplayName("超时未接单：自动退款并回补库存")
    void cancelUnacceptedRefundsAndRestoresStock() {
        Order order = order(1L, OrderStatus.PAID);
        order.setPaidAt(LocalDateTime.now().minusMinutes(20));

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(orderRepository.cancelIfStatus(eq(1L), eq("PAID"), eq("REFUNDED"), anyString(), any()))
                .thenReturn(1);
        when(orderItemRepository.findByOrderIdOrderByIdAsc(1L))
                .thenReturn(List.of(orderItem(1L, 10L, 2)));

        assertTrue(orderService.cancelUnacceptedOrder(1L, 15));

        verify(dishRepository).restoreStock(10L, 2);
    }

    @Test
    @DisplayName("未到超时时间：不动订单")
    void cancelUnacceptedIgnoresFreshOrder() {
        Order order = order(1L, OrderStatus.PAID);
        order.setPaidAt(LocalDateTime.now().minusMinutes(3));

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        assertFalse(orderService.cancelUnacceptedOrder(1L, 15));
        verify(orderRepository, never()).cancelIfStatus(anyLong(), anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("店铺配了 0（不自动取消）：即使早就超时也不动")
    void cancelUnacceptedSkippedWhenDisabled() {
        assertFalse(orderService.cancelUnacceptedOrder(1L, 0));
        verify(orderRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("商家恰好在这一刻接单：条件更新影响 0 行，不回补库存")
    void cancelUnacceptedDoesNotRestoreStockWhenAcceptedConcurrently() {
        Order order = order(1L, OrderStatus.PAID);
        order.setPaidAt(LocalDateTime.now().minusMinutes(30));

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        // 状态已被商家改成 ACCEPTED，条件更新命中 0 行
        when(orderRepository.cancelIfStatus(eq(1L), eq("PAID"), eq("REFUNDED"), anyString(), any()))
                .thenReturn(0);

        assertFalse(orderService.cancelUnacceptedOrder(1L, 15));
        verify(dishRepository, never()).restoreStock(anyLong(), anyInt());
    }

    // ==================== 测试夹具 ====================

    private Shop orderableShop() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setRestaurantId(1L);
        shop.setMerchantId(9L);
        shop.setName("一食堂 · 面档");
        shop.setAuditStatus(ShopAuditStatus.APPROVED);
        shop.setOnShelf(true);
        shop.setStatus(ShopStatus.OPEN);
        return shop;
    }

    private Dish dish(long id, String price) {
        Dish dish = new Dish();
        dish.setId(id);
        dish.setShopId(1L);
        dish.setName("牛肉面");
        dish.setPrice(new BigDecimal(price));
        dish.setStock(10);
        dish.setStatus(DishStatus.ON_SALE);
        return dish;
    }

    private Order order(long id, OrderStatus status) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNo("CO20261125120000" + id);
        order.setAccountId(7L);
        order.setShopId(1L);
        order.setOrderType(OrderType.PICKUP);
        order.setTotalAmount(new BigDecimal("20.00"));
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setStatus(status);
        order.setPickupCode("1234");
        order.setCreatedAt(LocalDateTime.now());
        return order;
    }

    private OrderItem orderItem(long orderId, long dishId, int quantity) {
        OrderItem item = new OrderItem();
        item.setOrderId(orderId);
        item.setDishId(dishId);
        item.setDishName("牛肉面");
        item.setDishPrice(new BigDecimal("10.00"));
        item.setQuantity(quantity);
        item.setSubtotal(new BigDecimal("10.00").multiply(BigDecimal.valueOf(quantity)));
        return item;
    }
}
