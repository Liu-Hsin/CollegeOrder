package com.collegeorder.order;

import com.collegeorder.catalog.Shop;
import com.collegeorder.catalog.ShopRepository;
import com.collegeorder.config.AppProperties;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订单超时守护，两个阶段：
 *
 * <ol>
 *   <li><b>未支付</b>：学生下单即扣库存，不付款库存会被永久占住。超时即取消并回补。</li>
 *   <li><b>已支付但商家没接单</b>：付款后无人处理，钱压在平台、库存被占、顾客干等。
 *       超过店铺配置的时长后自动退款并回补。</li>
 * </ol>
 *
 * <p>两段都靠条件更新推进状态，与商家手动操作撞车时以数据库状态为准，不会重复退款。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutTask {

    /**
     * 所有店铺里允许的最短自动取消时长，用它做粗筛阈值：
     * 比它更新的订单不可能超时，不必逐笔查店铺配置。
     */
    private static final int MIN_ACCEPT_TIMEOUT_MINUTES = 5;

    private final OrderRepository orderRepository;
    private final ShopRepository shopRepository;
    private final OrderService orderService;
    private final AppProperties appProperties;

    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void cancelExpiredOrders() {
        cancelUnpaidOrders();
        cancelUnacceptedOrders();
    }

    private void cancelUnpaidOrders() {
        Duration timeout = appProperties.getOrderPolicy().getPayTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return;
        }

        LocalDateTime deadline = LocalDateTime.now().minus(timeout);
        List<Order> candidates =
                orderRepository.findByStatusAndCreatedAtBefore(OrderStatus.PENDING_PAYMENT, deadline);
        if (candidates.isEmpty()) {
            return;
        }

        int cancelled = 0;
        for (Order order : candidates) {
            try {
                if (orderService.cancelExpiredOrder(order.getId())) {
                    cancelled++;
                }
            } catch (Exception e) {
                // 单笔失败不影响其余订单，下一轮还会再扫到
                log.warn("自动取消超时订单失败 orderId={}", order.getId(), e);
            }
        }
        log.info("超时未支付扫描：候选 {} 笔，实际取消 {} 笔", candidates.size(), cancelled);
    }

    private void cancelUnacceptedOrders() {
        LocalDateTime coarseDeadline = LocalDateTime.now().minusMinutes(MIN_ACCEPT_TIMEOUT_MINUTES);
        List<Order> candidates =
                orderRepository.findByStatusAndPaidAtBefore(OrderStatus.PAID, coarseDeadline);
        if (candidates.isEmpty()) {
            return;
        }

        // 一次把所有涉及店铺的配置捞出来，避免逐单查库
        Set<Long> shopIds = candidates.stream().map(Order::getShopId).collect(Collectors.toSet());
        Map<Long, Integer> timeouts = shopRepository.findAllById(shopIds).stream()
                .collect(Collectors.toMap(Shop::getId, Shop::getAcceptTimeoutMinutes, (a, b) -> a));

        int refunded = 0;
        for (Order order : candidates) {
            // 缺配置按 0 处理：宁可不动，也不要在配置缺失时误退款
            int minutes = timeouts.getOrDefault(order.getShopId(), 0);
            try {
                if (orderService.cancelUnacceptedOrder(order.getId(), minutes)) {
                    refunded++;
                }
            } catch (Exception e) {
                log.warn("自动退款超时未接单订单失败 orderId={}", order.getId(), e);
            }
        }
        log.info("超时未接单扫描：候选 {} 笔，实际退款 {} 笔", candidates.size(), refunded);
    }
}
