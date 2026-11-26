package com.collegeorder.order;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Page<Order> findByAccountId(Long accountId, Pageable pageable);

    Page<Order> findByShopId(Long shopId, Pageable pageable);

    Page<Order> findByShopIdAndStatus(Long shopId, OrderStatus status, Pageable pageable);

    Page<Order> findByShopIdAndStatusIn(Long shopId, Collection<OrderStatus> statuses, Pageable pageable);

    Optional<Order> findByIdAndAccountId(Long id, Long accountId);

    Optional<Order> findByIdAndShopId(Long id, Long shopId);

    Optional<Order> findByOrderNo(String orderNo);

    boolean existsByOrderNo(String orderNo);

    /** 取餐码判重：同一店铺内、仍在流程中的订单不能共用一个码。 */
    boolean existsByShopIdAndPickupCodeAndStatusIn(
            Long shopId, String pickupCode, Collection<OrderStatus> statuses);

    long countByShopIdAndStatusIn(Long shopId, Collection<OrderStatus> statuses);

    /** 超时未支付的订单（供定时任务粗筛，精确截止时间在服务层事务内再判一次）。 */
    List<Order> findByStatusAndCreatedAtBefore(OrderStatus status, LocalDateTime before);

    /**
     * 已支付但可能超时未接单的订单（粗筛）。
     *
     * <p>调用方传的 before 使用「所有店铺里最短的超时时长」保守取值，
     * 再在服务层按各店自己的配置精确判断——不同店铺的超时时长不同，
     * 无法在一条 SQL 里表达。
     */
    List<Order> findByStatusAndPaidAtBefore(OrderStatus status, LocalDateTime before);

    /** 经营看板：某店铺在时间区间内、指定状态的订单。 */
    List<Order> findByShopIdAndCreatedAtBetweenAndStatusIn(
            Long shopId,
            LocalDateTime from,
            LocalDateTime to,
            Collection<OrderStatus> statuses);

    /**
     * 条件更新：只有当订单仍处于 expected 状态时才改成 target。
     *
     * <p>用原生 SQL 是因为 JPQL 里 ORDER 是保留字，`update Order o` 会解析失败。
     * 返回 0 表示状态已被别人改过（例如用户刚好完成支付），调用方不得再回补库存。
     *
     * <p>原生 SQL 绕过 JPA 的 {@code @Version} 机制，所以这里手动 {@code version = version + 1}：
     * 否则内存里已加载的订单实体仍持有旧版本号，后续 save 会静默覆盖本次修改。
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE orders SET status = :target, cancelled_at = :now, cancel_reason = :reason, "
            + "version = version + 1 WHERE id = :id AND status = :expected", nativeQuery = true)
    int cancelIfStatus(
            @Param("id") Long id,
            @Param("expected") String expected,
            @Param("target") String target,
            @Param("reason") String reason,
            @Param("now") LocalDateTime now);
}
