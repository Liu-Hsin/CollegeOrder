package com.collegeorder.auth;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 刷新令牌清理。
 *
 * <p>每次登录/刷新都会往 refresh_token 插一行，正常轮换只会把旧行标记为已吊销，
 * 不会删除。不清理的话这张表会随着使用量单调增长，索引变大、查询变慢。
 * 每天凌晨清掉已过期的，以及吊销超过 7 天的（留几天便于排查「刚被踢下线」的工单）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCleanupTask {

    /** 已吊销令牌的保留时长。 */
    private static final int REVOKED_RETENTION_DAYS = 7;

    private final RefreshTokenRepository refreshTokenRepository;

    @Scheduled(cron = "0 20 4 * * *")
    @Transactional
    public void purgeStaleTokens() {
        LocalDateTime now = LocalDateTime.now();
        int deleted = refreshTokenRepository.deleteStale(now, now.minusDays(REVOKED_RETENTION_DAYS));
        if (deleted > 0) {
            log.info("清理过期/已吊销刷新令牌 {} 条", deleted);
        }
    }
}
