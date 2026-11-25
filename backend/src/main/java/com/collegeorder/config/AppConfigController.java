package com.collegeorder.config;

import com.collegeorder.common.ApiResponse;
import com.collegeorder.settings.AppSettingService;
import java.math.BigDecimal;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前端需要展示、但由后端配置决定的业务参数。
 *
 * <p>这些值原先在前端写死了一份（结算页的教师折扣率、餐品页的库存预警阈值），
 * 改后端配置时必须记得同步改前端，漏改就会出现「结算页显示 95 折、实际按 9 折扣款」
 * 这类对不上账的问题。改为启动时下发，配置只有一处来源。
 *
 * <p>路径挂在 {@code /api/public/**} 下，匿名可读：这些值本来就展示给学生看，
 * 不含任何密钥或内部信息。
 */
@RestController
@RequestMapping("/api/public/app-config")
@RequiredArgsConstructor
public class AppConfigController {

    private final AppProperties properties;

    private final AppSettingService appSettingService;

    @GetMapping
    public ApiResponse<AppConfigView> current() {
        AppProperties.OrderPolicy policy = properties.getOrderPolicy();
        Duration payTimeout = policy.getPayTimeout();
        return ApiResponse.ok(new AppConfigView(
                policy.getTeacherDiscountRate(),
                properties.getStock().getLowThreshold(),
                policy.getPickupMinMinutes(),
                policy.getPickupMaxMinutes(),
                payTimeout == null ? 0L : payTimeout.toMinutes(),
                appSettingService.isRegistrationEnabled()));
    }

    /**
     * @param teacherDiscountRate 教师结算折扣率，0.95 表示九五折
     * @param lowStockThreshold   库存低于等于该值时高亮预警
     * @param pickupMinMinutes    预约取餐的最短提前量（分钟）
     * @param pickupMaxMinutes    预约取餐的最长提前量（分钟）
     * @param payTimeoutMinutes   未支付订单保留时长（分钟），0 表示不自动取消
     * @param registrationEnabled 是否开放自助注册，关闭时注册页应直接给出提示
     */
    public record AppConfigView(
            BigDecimal teacherDiscountRate,
            int lowStockThreshold,
            int pickupMinMinutes,
            int pickupMaxMinutes,
            long payTimeoutMinutes,
            boolean registrationEnabled) {
    }
}
