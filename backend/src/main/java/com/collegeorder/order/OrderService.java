package com.collegeorder.order;

import com.collegeorder.account.AccountRole;
import com.collegeorder.account.UserAddress;
import com.collegeorder.account.UserAddressRepository;
import com.collegeorder.catalog.Dish;
import com.collegeorder.catalog.DishRepository;
import com.collegeorder.catalog.DishStatus;
import com.collegeorder.catalog.Restaurant;
import com.collegeorder.catalog.RestaurantRepository;
import com.collegeorder.catalog.RestaurantStatus;
import com.collegeorder.catalog.Shop;
import com.collegeorder.catalog.ShopAccessService;
import com.collegeorder.catalog.ShopRepository;
import com.collegeorder.common.BizException;
import com.collegeorder.common.PageResult;
import com.collegeorder.config.AppProperties;
import com.collegeorder.order.dto.CreateOrderRequest;
import com.collegeorder.order.dto.OrderView;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单核心服务：下单扣库存、状态机推进、取消退款回滚库存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DateTimeFormatter ORDER_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /**
     * 仍占用取餐码的订单状态。取餐码在接单时才分配，所以只有接单之后的订单会占号；
     * 顾客取走后（COMPLETED）号码即可复用，否则一家店每天几千单会把 9000 个号用光。
     */
    private static final List<OrderStatus> CODES_IN_USE = List.of(
            OrderStatus.ACCEPTED,
            OrderStatus.READY);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final DishRepository dishRepository;
    private final ShopRepository shopRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserAddressRepository addressRepository;
    private final ShopAccessService shopAccessService;
    private final AppProperties appProperties;

    // ==================== 学生 / 教师端 ====================

    @Transactional
    public OrderView create(Long accountId, AccountRole role, CreateOrderRequest request) {
        OrderType orderType = parseOrderType(request.orderType());

        Shop shop = shopRepository.findById(request.shopId())
                .orElseThrow(() -> BizException.notFound("店铺不存在"));
        if (!shop.isOrderable()) {
            throw BizException.business("店铺当前不可接单");
        }
        Restaurant restaurant = restaurantRepository.findById(shop.getRestaurantId()).orElse(null);
        if (restaurant != null && restaurant.getStatus() != RestaurantStatus.OPEN) {
            throw BizException.business("所属餐厅已停业，暂不可下单");
        }
        if (restaurant != null && restaurant.isTeacherOnly() && role != AccountRole.TEACHER) {
            throw BizException.business("该餐厅仅对教师开放");
        }

        Map<Long, Integer> quantities = mergeItems(request.items());
        Map<Long, Dish> dishMap = loadDishes(quantities.keySet());

        String addressSnapshot = null;
        if (orderType == OrderType.DELIVERY) {
            if (request.addressId() == null) {
                throw BizException.badRequest("配送订单必须选择收货地址");
            }
            UserAddress address = addressRepository.findByIdAndAccountId(request.addressId(), accountId)
                    .orElseThrow(() -> BizException.notFound("收货地址不存在"));
            addressSnapshot = address.getContactName() + " " + address.getContactPhone() + " "
                    + address.fullAddress();
        }

        BigDecimal total = BigDecimal.ZERO;
        List<OrderItem> pendingItems = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            Dish dish = dishMap.get(entry.getKey());
            int quantity = entry.getValue();

            if (!dish.getShopId().equals(shop.getId())) {
                throw BizException.badRequest("餐品不属于该店铺：" + dish.getName());
            }
            if (dish.getStatus() != DishStatus.ON_SALE) {
                throw BizException.business("餐品已下架：" + dish.getName());
            }
            int affected = dishRepository.deductStock(dish.getId(), quantity);
            if (affected == 0) {
                throw BizException.business("库存不足：" + dish.getName());
            }

            BigDecimal subtotal = dish.getPrice().multiply(BigDecimal.valueOf(quantity));
            total = total.add(subtotal);

            OrderItem item = new OrderItem();
            item.setDishId(dish.getId());
            item.setDishName(dish.getName());
            item.setDishPrice(dish.getPrice());
            item.setQuantity(quantity);
            item.setSubtotal(subtotal);
            pendingItems.add(item);
        }

        // 教师折扣：discount = 原价 × (1 - 折扣率)，四舍五入到分；实付 = 原价 - 折扣。
        BigDecimal discount = BigDecimal.ZERO;
        if (role == AccountRole.TEACHER) {
            BigDecimal rate = appProperties.getOrderPolicy().getTeacherDiscountRate();
            if (rate.compareTo(BigDecimal.ONE) < 0) {
                discount = total.multiply(BigDecimal.ONE.subtract(rate))
                        .setScale(2, java.math.RoundingMode.HALF_UP);
            }
        }
        BigDecimal payable = total.subtract(discount);

        // 预约取餐仅教师可用，且必须在 [now+min, now+max] 窗口内。
        LocalDateTime expectedPickupAt = null;
        if (request.expectedPickupAt() != null) {
            if (role != AccountRole.TEACHER) {
                throw BizException.badRequest("仅教师账号可以预约取餐时间");
            }
            validatePickupWindow(request.expectedPickupAt());
            expectedPickupAt = request.expectedPickupAt();
        }

        Order order = new Order();
        order.setOrderNo(nextOrderNo());
        order.setAccountId(accountId);
        order.setShopId(shop.getId());
        order.setOrderType(orderType);
        order.setAddressSnapshot(addressSnapshot);
        order.setTotalAmount(payable);
        order.setDiscountAmount(discount);
        order.setExpectedPickupAt(expectedPickupAt);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setRemark(request.remark());
        // 取餐码不在这里生成：只有商家接单（或自动接单）时才分配，
        // 避免下单未支付就占用号码，也避免顾客在尚未确认接单时以为可以取餐。
        order.setCreatedAt(LocalDateTime.now());
        orderRepository.save(order);

        for (OrderItem item : pendingItems) {
            item.setOrderId(order.getId());
        }
        orderItemRepository.saveAll(pendingItems);

        log.info("订单创建成功 orderNo={} accountId={} amount={} discount={} role={}",
                order.getOrderNo(), accountId, payable, discount, role);
        return toView(order, shop.getName(), pendingItems);
    }

    @Transactional
    public OrderView pay(Long accountId, Long orderId) {
        Order order = orderRepository.findByIdAndAccountId(orderId, accountId)
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw BizException.business("订单当前状态不可支付");
        }
        order.transitionTo(OrderStatus.PAID);

        // 店铺开了自动接单：付款成功的同一事务里直接进 ACCEPTED 并分配取餐码，
        // 顾客付完款立刻就能看到号，不用等商家点一下。
        Shop shop = shopRepository.findById(order.getShopId()).orElse(null);
        if (shop != null && shop.isAutoAccept()) {
            order.transitionTo(OrderStatus.ACCEPTED);
            order.setPickupCode(nextPickupCode(shop.getId()));
            log.info("自动接单 orderNo={} pickupCode={}", order.getOrderNo(), order.getPickupCode());
        }
        orderRepository.save(order);
        log.info("订单支付成功（模拟）orderNo={}", order.getOrderNo());
        return toView(order);
    }

    @Transactional
    public OrderView cancelByCustomer(Long accountId, Long orderId, String reason) {
        Order order = orderRepository.findByIdAndAccountId(orderId, accountId)
                .orElseThrow(() -> BizException.notFound("订单不存在"));

        OrderStatus current = order.getStatus();
        OrderStatus target;
        if (current == OrderStatus.PENDING_PAYMENT) {
            target = OrderStatus.CANCELLED;
        } else if (current == OrderStatus.PAID) {
            target = OrderStatus.REFUNDED;
        } else if (current == OrderStatus.CANCELLED || current == OrderStatus.REFUNDED) {
            throw BizException.business("订单已取消，无需重复操作");
        } else {
            throw BizException.business("商家已接单，无法自助取消，请联系店铺");
        }
        String finalReason = reason == null || reason.isBlank() ? "用户取消" : reason;

        // 条件更新而非 save：连点两次「取消」时只有一个请求能命中，
        // 另一个拿到 0 行直接报冲突，库存只会被回补一次。
        int affected = orderRepository.cancelIfStatus(
                orderId, current.name(), target.name(), finalReason, LocalDateTime.now());
        if (affected == 0) {
            throw BizException.conflict("订单状态已变化，请刷新后重试");
        }
        restoreStock(orderId);

        Order cancelled = orderRepository.findById(orderId)
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        log.info("订单取消 orderNo={} 最终状态={}", cancelled.getOrderNo(), cancelled.getStatus());
        return toView(cancelled);
    }

    /**
     * 支付超时自动取消。条件更新保证不会把「刚好在这一刻支付成功」的订单误取消，
     * 库存也只在真正取消成功（affected == 1）时回补。
     *
     * @return 是否真的取消了
     */
    @Transactional
    public boolean cancelExpiredOrder(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PENDING_PAYMENT || order.getCreatedAt() == null) {
            return false;
        }
        Duration timeout = appProperties.getOrderPolicy().getPayTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return false;
        }
        if (LocalDateTime.now().isBefore(order.getCreatedAt().plus(timeout))) {
            return false;
        }
        int affected = orderRepository.cancelIfStatus(
                orderId,
                OrderStatus.PENDING_PAYMENT.name(),
                OrderStatus.CANCELLED.name(),
                "超时未支付，系统自动取消",
                LocalDateTime.now());
        if (affected == 0) {
            return false;
        }
        restoreStock(orderId);
        log.info("订单支付超时已自动取消 orderNo={}", order.getOrderNo());
        return true;
    }

    /**
     * 已支付但商家超时未接单：自动取消并退款、回补库存。
     *
     * <p>超时时长由店铺自己配置（{@code shop.accept_timeout_minutes}），由调用方传入，
     * 避免这里再查一次库造成 N+1。传 0 表示该店关闭了自动取消，直接返回 false。
     *
     * <p>状态跃迁走条件更新：如果商家刚好在这一刻点了接单，{@code cancelIfStatus} 影响 0 行，
     * 这里立刻放弃并<b>不回补库存</b>——否则会出现「已接单却退了库存」的错账。
     */
    @Transactional
    public boolean cancelUnacceptedOrder(Long orderId, int timeoutMinutes) {
        if (timeoutMinutes <= 0) {
            return false;
        }
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PAID || order.getPaidAt() == null) {
            return false;
        }
        if (LocalDateTime.now().isBefore(order.getPaidAt().plusMinutes(timeoutMinutes))) {
            return false;
        }
        int affected = orderRepository.cancelIfStatus(
                orderId,
                OrderStatus.PAID.name(),
                OrderStatus.REFUNDED.name(),
                "商家超时未接单，系统自动退款",
                LocalDateTime.now());
        if (affected == 0) {
            return false;
        }
        restoreStock(orderId);
        log.info("订单超时未接单已自动退款 orderNo={} shopId={} 超时时长={}分钟",
                order.getOrderNo(), order.getShopId(), timeoutMinutes);
        return true;
    }

    @Transactional(readOnly = true)
    public PageResult<OrderView> listMyOrders(Long accountId, int page, int size) {
        // 排序键必须与索引尾部对齐。idx_order_account 是 (account_id, created_at)，
        // 按 id DESC 排会让 MySQL 先取出全部匹配行再 filesort；改成 created_at DESC
        // 就能直接反向扫索引，只读 front 需要的 N 行（10 万行数据下已用 EXPLAIN 验证）。
        // created_at 与 id 同为插入序，精度到微秒，同店同微秒撞车实际不可能发生。
        Pageable pageable = PageRequest.of(Math.max(page - 1, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Order> orders = orderRepository.findByAccountId(accountId, pageable);
        return toPage(orders);
    }

    @Transactional(readOnly = true)
    public OrderView getMyOrder(Long accountId, Long orderId) {
        Order order = orderRepository.findByIdAndAccountId(orderId, accountId)
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        return toView(order);
    }

    // ==================== 商家端 ====================

    @Transactional(readOnly = true)
    public PageResult<OrderView> listShopOrders(Long merchantId, String status, int page, int size) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        // 同 listMyOrders：索引是 (shop_id, status, created_at)，按 created_at 排可直接反向扫。
        // 不带 status 时走新增的 (shop_id, created_at)，同样不需要排序。
        Pageable pageable = PageRequest.of(Math.max(page - 1, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Order> orders = status == null || status.isBlank()
                ? orderRepository.findByShopId(shop.getId(), pageable)
                : orderRepository.findByShopIdAndStatus(shop.getId(), parseStatus(status), pageable);
        return toPage(orders);
    }

    @Transactional
    public OrderView accept(Long merchantId, Long orderId) {
        Order order = requireShopOrder(merchantId, orderId);
        requireStatus(order, OrderStatus.PAID, "只有待接单的订单可以接单");
        order.transitionTo(OrderStatus.ACCEPTED);
        // 取餐码在接单这一刻才分配：此前顾客手里没有号，也就不会跑到档口空等。
        order.setPickupCode(nextPickupCode(order.getShopId()));
        orderRepository.save(order);
        log.info("商家接单 orderNo={} pickupCode={}", order.getOrderNo(), order.getPickupCode());
        return toView(order);
    }

    @Transactional
    public OrderView reject(Long merchantId, Long orderId, String reason) {
        Order order = requireShopOrder(merchantId, orderId);
        requireStatus(order, OrderStatus.PAID, "只有待接单的订单可以拒单");
        String finalReason = reason == null || reason.isBlank() ? "商家拒单" : reason;

        // 与客服取消同理：拒单和顾客自助取消可能同时发生，只有一方能改成功。
        int affected = orderRepository.cancelIfStatus(
                orderId, OrderStatus.PAID.name(), OrderStatus.REFUNDED.name(), finalReason,
                LocalDateTime.now());
        if (affected == 0) {
            throw BizException.conflict("订单状态已变化，请刷新后重试");
        }
        restoreStock(orderId);

        return toView(orderRepository.findById(orderId)
                .orElseThrow(() -> BizException.notFound("订单不存在")));
    }

    @Transactional
    public OrderView markReady(Long merchantId, Long orderId) {
        Order order = requireShopOrder(merchantId, orderId);
        requireStatus(order, OrderStatus.ACCEPTED, "只有制作中的订单可以出餐");
        order.transitionTo(OrderStatus.READY);
        orderRepository.save(order);
        return toView(order);
    }

    @Transactional
    public OrderView complete(Long merchantId, Long orderId) {
        Order order = requireShopOrder(merchantId, orderId);
        requireStatus(order, OrderStatus.READY, "只有待取餐的订单可以完成");
        order.transitionTo(OrderStatus.COMPLETED);
        orderRepository.save(order);
        return toView(order);
    }

    // ==================== 内部工具 ====================

    private Order requireShopOrder(Long merchantId, Long orderId) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        return orderRepository.findByIdAndShopId(orderId, shop.getId())
                .orElseThrow(() -> BizException.notFound("订单不存在"));
    }

    private void requireStatus(Order order, OrderStatus expected, String message) {
        if (order.getStatus() != expected) {
            throw BizException.business(message);
        }
    }

    private void restoreStock(Long orderId) {
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(orderId);
        for (OrderItem item : items) {
            dishRepository.restoreStock(item.getDishId(), item.getQuantity());
        }
    }

    private Map<Long, Integer> mergeItems(List<CreateOrderRequest.Item> items) {
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (CreateOrderRequest.Item item : items) {
            merged.merge(item.dishId(), item.quantity(), Integer::sum);
        }
        return merged;
    }

    private Map<Long, Dish> loadDishes(Collection<Long> dishIds) {
        Map<Long, Dish> map = dishRepository.findAllById(dishIds).stream()
                .collect(Collectors.toMap(Dish::getId, d -> d));
        // 客户端可能提交已删除的餐品 id（菜单页缓存未刷新）。这里必须显式报错：
        // 直接放过去，后面 dish.getShopId() 会 NPE，前端只会看到 500。
        for (Long dishId : dishIds) {
            if (!map.containsKey(dishId)) {
                throw BizException.notFound("餐品不存在或已下架，请刷新菜单后重试");
            }
        }
        return map;
    }

    /** 列表接口：先把关联数据批量查完，再逐条装配视图。 */
    private PageResult<OrderView> toPage(Page<Order> page) {
        return PageResult.of(page, toViews(page.getContent()));
    }

    private List<OrderView> toViews(List<Order> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        Map<Long, List<OrderItem>> itemsByOrder = orderItemRepository
                .findByOrderIdInOrderByIdAsc(orderIds).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));

        Set<Long> shopIds = orders.stream().map(Order::getShopId).collect(Collectors.toSet());
        Map<Long, String> shopNames = shopRepository.findAllById(shopIds).stream()
                .collect(Collectors.toMap(Shop::getId, Shop::getName));

        return orders.stream()
                .map(order -> toView(
                        order,
                        shopNames.getOrDefault(order.getShopId(), "未知店铺"),
                        itemsByOrder.getOrDefault(order.getId(), List.of())))
                .toList();
    }

    private OrderView toView(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(order.getId());
        String shopName = shopRepository.findById(order.getShopId())
                .map(Shop::getName)
                .orElse("未知店铺");
        return toView(order, shopName, items);
    }

    private OrderView toView(Order order, String shopName, List<OrderItem> items) {
        List<OrderView.ItemView> itemViews = items.stream()
                .map(i -> new OrderView.ItemView(
                        i.getDishId(), i.getDishName(), i.getDishPrice(), i.getQuantity(), i.getSubtotal()))
                .toList();
        LocalDateTime payDeadline = order.getStatus() == OrderStatus.PENDING_PAYMENT && order.getCreatedAt() != null
                ? order.getCreatedAt().plus(appProperties.getOrderPolicy().getPayTimeout())
                : null;
        // 取餐码只在接单之后才有意义。历史上老订单在下单时就分配了码，
        // 这里按状态统一收口，避免「还没接单就把取餐码亮给顾客」。
        String pickupCode = exposesPickupCode(order.getStatus()) ? order.getPickupCode() : null;
        return new OrderView(
                order.getId(),
                order.getOrderNo(),
                order.getShopId(),
                shopName,
                order.getOrderType().name(),
                order.getOrderType().getLabel(),
                order.getAddressSnapshot(),
                order.getTotalAmount(),
                order.getDiscountAmount(),
                order.getExpectedPickupAt(),
                order.getStatus().name(),
                order.getStatus().getLabel(),
                order.getRemark(),
                pickupCode,
                order.getCreatedAt(),
                payDeadline,
                itemViews);
    }

    /** 接单之后（含已取餐）才把取餐码返回给前端。 */
    private boolean exposesPickupCode(OrderStatus status) {
        return status == OrderStatus.ACCEPTED
                || status == OrderStatus.READY
                || status == OrderStatus.COMPLETED;
    }

    private OrderType parseOrderType(String value) {
        try {
            return OrderType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw BizException.badRequest("取餐方式只能是 PICKUP 或 DELIVERY");
        }
    }

    private OrderStatus parseStatus(String value) {
        try {
            return OrderStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw BizException.badRequest("订单状态非法");
        }
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    /**
     * 预约取餐窗口校验：不得早于 now + pickupMinMinutes，不得晚于 now + pickupMaxMinutes。
     * 秒级误差（请求构造与到达之间的漂移）给 1 分钟宽容度。
     */
    private void validatePickupWindow(LocalDateTime expected) {
        LocalDateTime now = LocalDateTime.now();
        int min = appProperties.getOrderPolicy().getPickupMinMinutes();
        int max = appProperties.getOrderPolicy().getPickupMaxMinutes();
        if (expected.isBefore(now.plusMinutes(min).minusMinutes(1))) {
            throw BizException.badRequest("预约取餐时间至少提前 " + min + " 分钟");
        }
        if (expected.isAfter(now.plusMinutes(max))) {
            throw BizException.badRequest("预约取餐时间最多提前 " + max + " 分钟");
        }
    }

    /**
     * 订单号 = CO + 秒级时间戳 + 6 位随机数。
     *
     * <p>order_no 上有唯一索引，靠随机数撞车虽然概率极低，但一旦撞上就是
     * DataIntegrityViolation（500）而不是重试，所以在生成阶段先查一次重。
     */
    private String nextOrderNo() {
        String timestamp = LocalDateTime.now().format(ORDER_NO_FORMAT);
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "CO" + timestamp
                    + ThreadLocalRandom.current().nextInt(100_000, 1_000_000);
            if (!orderRepository.existsByOrderNo(candidate)) {
                return candidate;
            }
        }
        throw BizException.business("订单号生成失败，请稍后重试");
    }

    /**
     * 取餐码：同店 4 位数字，且不与仍在流程中的订单重复。
     *
     * <p>原先纯随机、不判重，两个顾客可能拿到同一个码，档口出餐时无法区分。
     */
    private String nextPickupCode(Long shopId) {
        for (int attempt = 0; attempt < 30; attempt++) {
            String candidate = String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10_000));
            if (!orderRepository.existsByShopIdAndPickupCodeAndStatusIn(shopId, candidate, CODES_IN_USE)) {
                return candidate;
            }
        }
        throw BizException.business("取餐码分配失败，请稍后重试");
    }
}
