package com.collegeorder.order;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderIdOrderByIdAsc(Long orderId);

    List<OrderItem> findByOrderIdIn(Collection<Long> orderIds);

    /** 批量取多张订单的明细，供列表接口一次性装配，避免逐单查询（N+1）。 */
    List<OrderItem> findByOrderIdInOrderByIdAsc(Collection<Long> orderIds);
}
