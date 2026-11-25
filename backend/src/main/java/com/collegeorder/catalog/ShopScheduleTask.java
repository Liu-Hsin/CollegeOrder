package com.collegeorder.catalog;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 按商家填写的营业时间自动开关店。
 *
 * <p>只处理 autoSchedule=true 且营业时间能被解析的店铺；时间格式不规范时不干预，
 * 避免商家随手写一句"全天营业"就被系统强行关店。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShopScheduleTask {

    private final ShopRepository shopRepository;

    @Scheduled(initialDelay = 20_000, fixedDelay = 60_000)
    public void syncStatusByBusinessHours() {
        LocalTime now = LocalTime.now();
        List<Shop> shops = shopRepository.findByAutoScheduleTrue();
        if (shops.isEmpty()) {
            return;
        }

        int opened = 0;
        int closed = 0;
        for (Shop shop : shops) {
            Optional<BusinessHours.Window> window = BusinessHours.parse(shop.getBusinessHours());
            if (window.isEmpty()) {
                continue;
            }
            ShopStatus desired = window.get().contains(now) ? ShopStatus.OPEN : ShopStatus.CLOSED;
            if (shop.getStatus() == desired) {
                continue;
            }
            shop.setStatus(desired);
            shopRepository.save(shop);
            if (desired == ShopStatus.OPEN) {
                opened++;
            } else {
                closed++;
            }
        }

        if (opened + closed > 0) {
            log.info("营业时间自动开关店：开门 {} 家，关门 {} 家", opened, closed);
        }
    }
}
