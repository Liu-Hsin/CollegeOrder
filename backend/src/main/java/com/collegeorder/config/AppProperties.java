package com.collegeorder.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 应用级配置。全部来自环境变量，启动时集中校验，缺失即失败。
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    @Valid
    private Jwt jwt = new Jwt();

    @Valid
    private Cors cors = new Cors();

    @Valid
    private OrderPolicy orderPolicy = new OrderPolicy();

    @Valid
    private Upload upload = new Upload();

    @Valid
    private Stock stock = new Stock();

    @Valid
    private Wx wx = new Wx();

    /**
     * 微信小程序登录配置。
     *
     * <p>AppSecret 只从环境变量读取，不写进配置文件、不下发前端、不进日志。
     * 留空时 {@code /api/auth/token/wx-login} 会明确报「未配置」，
     * 前端据此降级到账号密码登录，而不是拿到一个假会话。
     */
    @Getter
    @Setter
    public static class Wx {

        private String appId = "";

        private String appSecret = "";

        public boolean isConfigured() {
            return appId != null && !appId.isBlank()
                    && appSecret != null && !appSecret.isBlank();
        }
    }

    @Getter
    @Setter
    public static class Upload {

        /**
         * 图片落盘目录。相对路径以进程工作目录为基准，生产环境建议给绝对路径。
         */
        private String dir = "./uploads";

        /** 单张图片大小上限（字节），需与 spring.servlet.multipart.max-file-size 保持一致。 */
        private long maxBytes = 5 * 1024 * 1024;
    }

    @Getter
    @Setter
    public static class Stock {

        /** 库存小于等于该值时进入预警（前端常量需与本值保持一致）。 */
        @Min(value = 0, message = "库存预警阈值不能为负数")
        private int lowThreshold = 5;
    }

    @Getter
    @Setter
    public static class OrderPolicy {

        /**
         * 未支付订单的保留时长，超时后由定时任务自动取消并回补库存。
         * 设为 0 或负数可关闭自动取消（不推荐）。
         */
        private Duration payTimeout = Duration.ofMinutes(15);

        /**
         * 教师结算折扣率，0.95 表示九五折。设为 1 表示不打折。
         * 只作用于餐品小计，配送费等若将来引入需另行处理。
         */
        @DecimalMin(value = "0.0", inclusive = false, message = "教师折扣率必须大于 0")
        @DecimalMax(value = "1.0", message = "教师折扣率不能大于 1")
        private BigDecimal teacherDiscountRate = new BigDecimal("0.95");

        /** 预约取餐的最短提前量（分钟），低于该值直接按立即取餐处理会更有意义。 */
        @Min(value = 1, message = "预约最小提前量至少 1 分钟")
        private int pickupMinMinutes = 5;

        /** 预约取餐的最长可提前量（分钟），防止填到下个月。 */
        @Min(value = 10, message = "预约最大提前量至少 10 分钟")
        private int pickupMaxMinutes = 120;
    }

    @Getter
    @Setter
    public static class Jwt {

        @NotBlank(message = "JWT_SECRET 必须配置")
        @Size(min = 32, message = "JWT_SECRET 长度至少 32 个字符")
        private String secret;

        private Duration accessTokenTtl = Duration.ofMinutes(30);

        private Duration refreshTokenTtl = Duration.ofDays(7);

        /**
         * 生产环境必须为 true（HTTPS 下才会下发 Cookie）。本地 http 调试设为 false。
         */
        private boolean cookieSecure = false;
    }

    @Getter
    @Setter
    public static class Cors {

        @NotEmpty(message = "CORS_ALLOWED_ORIGINS 不能为空")
        private List<String> allowedOrigins = List.of("http://localhost:5173");
    }
}
