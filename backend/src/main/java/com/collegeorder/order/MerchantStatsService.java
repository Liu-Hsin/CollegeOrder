package com.collegeorder.order;

import com.collegeorder.catalog.Dish;
import com.collegeorder.catalog.DishRepository;
import com.collegeorder.catalog.DishStatus;
import com.collegeorder.catalog.Shop;
import com.collegeorder.catalog.ShopAccessService;
import com.collegeorder.config.AppProperties;
import com.collegeorder.order.dto.MerchantStatsView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家经营看板统计。
 *
 * <p>数据量按单店 30 天估算很小，所以直接用「查订单 + 查明细 + 内存聚合」的写法，
 * 既避免写各家数据库有差异的聚合 SQL，也保证口径（哪些订单算营业额）只有一处定义。
 */
@Service
@RequiredArgsConstructor
public class MerchantStatsService {

    /** 计入营业额的订单状态：钱已经收到，且没有退。 */
    private static final List<OrderStatus> REVENUE_STATUSES = List.of(
            OrderStatus.PAID, OrderStatus.ACCEPTED, OrderStatus.READY, OrderStatus.COMPLETED);

    private static final List<Integer> ALLOWED_SPANS = List.of(1, 7, 30);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final DishRepository dishRepository;
    private final ShopAccessService shopAccessService;
    private final AppProperties appProperties;

    @Transactional(readOnly = true)
    public MerchantStatsView stats(Long merchantId, int days) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        int span = normalizeSpan(days);

        LocalDate today = LocalDate.now();
        LocalDateTime start = today.minusDays(span - 1L).atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        LocalDateTime prevStart = start.minusDays(span);

        List<Order> current = orderRepository.findByShopIdAndCreatedAtBetweenAndStatusIn(
                shop.getId(), start, end, REVENUE_STATUSES);
        List<Order> previous = orderRepository.findByShopIdAndCreatedAtBetweenAndStatusIn(
                shop.getId(), prevStart, start, REVENUE_STATUSES);

        BigDecimal revenue = sumAmount(current);
        BigDecimal prevRevenue = sumAmount(previous);
        BigDecimal avgTicket = current.isEmpty()
                ? BigDecimal.ZERO
                : revenue.divide(BigDecimal.valueOf(current.size()), 2, RoundingMode.HALF_UP);
        BigDecimal revenueTrend = prevRevenue.signum() == 0
                ? null
                : revenue.subtract(prevRevenue)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(prevRevenue, 1, RoundingMode.HALF_UP);

        return new MerchantStatsView(
                span,
                revenue,
                current.size(),
                avgTicket,
                prevRevenue,
                previous.size(),
                revenueTrend,
                appProperties.getStock().getLowThreshold(),
                pendingCounts(shop.getId()),
                topDishes(current),
                hourly(current),
                lowStock(shop.getId()));
    }

    private int normalizeSpan(int days) {
        return ALLOWED_SPANS.contains(days) ? days : 7;
    }

    private BigDecimal sumAmount(List<Order> orders) {
        return orders.stream()
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private MerchantStatsView.PendingCounts pendingCounts(Long shopId) {
        long paid = orderRepository.countByShopIdAndStatusIn(shopId, List.of(OrderStatus.PAID));
        long accepted = orderRepository.countByShopIdAndStatusIn(shopId, List.of(OrderStatus.ACCEPTED));
        long ready = orderRepository.countByShopIdAndStatusIn(shopId, List.of(OrderStatus.READY));
        return new MerchantStatsView.PendingCounts(paid, accepted, ready);
    }

    private List<MerchantStatsView.TopDish> topDishes(List<Order> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        List<OrderItem> items = orderItemRepository.findByOrderIdIn(orderIds);

        Map<String, Long> quantities = new HashMap<>();
        Map<String, BigDecimal> amounts = new HashMap<>();
        for (OrderItem item : items) {
            quantities.merge(item.getDishName(), (long) item.getQuantity(), Long::sum);
            amounts.merge(item.getDishName(), item.getSubtotal(), BigDecimal::add);
        }

        List<MerchantStatsView.TopDish> top = new ArrayList<>();
        quantities.forEach((name, quantity) ->
                top.add(new MerchantStatsView.TopDish(name, quantity, amounts.get(name))));
        return top.stream()
                .sorted(Comparator.comparingLong(MerchantStatsView.TopDish::quantity).reversed())
                .limit(8)
                .toList();
    }

    private List<MerchantStatsView.HourlyPoint> hourly(List<Order> orders) {
        long[] counts = new long[24];
        BigDecimal[] amounts = new BigDecimal[24];
        for (int i = 0; i < 24; i++) {
            amounts[i] = BigDecimal.ZERO;
        }
        for (Order order : orders) {
            int hour = order.getCreatedAt().getHour();
            counts[hour]++;
            amounts[hour] = amounts[hour].add(order.getTotalAmount());
        }
        List<MerchantStatsView.HourlyPoint> points = new ArrayList<>(24);
        for (int hour = 0; hour < 24; hour++) {
            points.add(new MerchantStatsView.HourlyPoint(hour, counts[hour], amounts[hour]));
        }
        return points;
    }

    private List<MerchantStatsView.LowStock> lowStock(Long shopId) {
        int threshold = appProperties.getStock().getLowThreshold();
        return dishRepository.findByShopIdOrderByIdAsc(shopId).stream()
                .filter(dish -> dish.getStatus() == DishStatus.ON_SALE)
                .filter(dish -> dish.getStock() <= threshold)
                .sorted(Comparator.comparingInt(Dish::getStock))
                .limit(8)
                .map(dish -> new MerchantStatsView.LowStock(
                        dish.getId(), dish.getName(), dish.getStock()))
                .toList();
    }
}
