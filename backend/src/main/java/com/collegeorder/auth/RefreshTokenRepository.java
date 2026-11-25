package com.collegeorder.auth;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :revokedAt where t.accountId = :accountId and t.revokedAt is null")
    void revokeAllOfAccount(@Param("accountId") Long accountId, @Param("revokedAt") LocalDateTime revokedAt);

    /**
     * 清理已经没用的令牌行：自然过期的，以及吊销已久（超过保留期）的。
     * 供 {@link TokenCleanupTask} 每日调用。
     */
    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :now "
            + "or (t.revokedAt is not null and t.revokedAt < :revokedBefore)")
    int deleteStale(@Param("now") LocalDateTime now, @Param("revokedBefore") LocalDateTime revokedBefore);
}
