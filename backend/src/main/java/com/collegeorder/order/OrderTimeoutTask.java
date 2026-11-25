package com.collegeorder.order;

import com.collegeorder.config.AppProperties;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 支付超时守护：学生下单即扣库存，若不付款，库存会被永久占住。
 * 这里每分钟扫一次超时未支付订单，取消并回补库存。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutTask {

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final AppProperties appProperties;

    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void cancelExpiredOrders() {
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
}
