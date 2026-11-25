package com.collegeorder.security;

import com.collegeorder.common.BizException;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 登录失败限流。
 *
 * <p>按用户名做固定窗口计数：连续 {@value #MAX_ATTEMPTS} 次密码错误后锁定
 * {@link #LOCK_DURATION}。目的是挡住最廉价的在线撞库——没有这一层，
 * 攻击者可以无限次尝试，BCrypt 再慢也只是拖时间。
 *
 * <p><strong>局限</strong>：计数存在本进程内存里，单实例有效。
 * 将来部署多节点或需要跨重启保留，应换成 Redis 计数。
 * 另外这里只管「同一用户名被反复试」，不按 IP 限流，分布式撞库仍需网关层配合。
 */
@Slf4j
@Component
public class LoginAttemptGuard {

    /** 连续失败多少次后锁定。公开出来是为了让管理端界面能如实展示当前策略。 */
    public static final int MAX_ATTEMPTS = 5;

    /** 锁定时长。 */
    public static final Duration LOCK_DURATION = Duration.ofMinutes(10);

    /** 计数窗口：超过这个时长没再失败，之前的次数就作废重来。 */
    private static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(10);

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    /**
     * 是否允许继续尝试登录。已被锁定则直接抛出 429。
     */
    public void checkAllowed(String username) {
        Attempt attempt = attempts.get(normalize(username));
        if (attempt == null) {
            return;
        }
        Instant now = Instant.now();
        if (attempt.lockedUntil != null && attempt.lockedUntil.isAfter(now)) {
            long minutes = Math.max(1, Duration.between(now, attempt.lockedUntil).toMinutes() + 1);
            throw BizException.tooManyRequests("密码错误次数过多，请 " + minutes + " 分钟后再试");
        }
    }

    public void recordFailure(String username) {
        attempts.compute(normalize(username), (key, existing) -> {
            Instant now = Instant.now();
            // 窗口内没再失败、且当前不处于锁定期，说明可以重新计数；
            // 仍在锁定期内则保留原记录，让累计次数继续往上走。
            boolean windowExpired = existing == null
                    || (existing.lastFailedAt.isBefore(now.minus(ATTEMPT_WINDOW))
                        && (existing.lockedUntil == null || existing.lockedUntil.isBefore(now)));
            Attempt attempt = windowExpired ? new Attempt() : existing;
            attempt.count++;
            attempt.lastFailedAt = now;
            if (attempt.count >= MAX_ATTEMPTS) {
                attempt.lockedUntil = now.plus(LOCK_DURATION);
                log.warn("登录失败次数达上限，账号临时锁定 username={} 失败次数={}", key, attempt.count);
            }
            return attempt;
        });
    }

    public void recordSuccess(String username) {
        attempts.remove(normalize(username));
    }

    /** 定期丢掉已经过期且解锁的条目，避免 map 随撞库用户名无限增长。 */
    @Scheduled(fixedDelay = 600_000, initialDelay = 600_000)
    public void evictStale() {
        Instant now = Instant.now();
        Iterator<Map.Entry<String, Attempt>> it = attempts.entrySet().iterator();
        while (it.hasNext()) {
            Attempt attempt = it.next().getValue();
            boolean lockExpired = attempt.lockedUntil == null || attempt.lockedUntil.isBefore(now);
            if (lockExpired && attempt.lastFailedAt.isBefore(now.minus(ATTEMPT_WINDOW))) {
                it.remove();
            }
        }
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private static final class Attempt {

        private int count;

        private Instant lastFailedAt = Instant.now();

        private Instant lockedUntil;
    }
}
