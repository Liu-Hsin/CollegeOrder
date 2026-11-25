package com.collegeorder.catalog;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ShopRepository extends JpaRepository<Shop, Long>, JpaSpecificationExecutor<Shop> {

    Optional<Shop> findByMerchantId(Long merchantId);

    boolean existsByMerchantId(Long merchantId);

    List<Shop> findByRestaurantIdOrderByIdAsc(Long restaurantId);

    List<Shop> findByRestaurantIdAndAuditStatusAndOnShelfTrueOrderByIdAsc(Long restaurantId, ShopAuditStatus auditStatus);

    List<Shop> findByAuditStatusAndOnShelfTrueOrderByIdAsc(ShopAuditStatus auditStatus);

    List<Shop> findByAuditStatusOrderByIdDesc(ShopAuditStatus auditStatus);

    List<Shop> findAllByOrderByIdDesc();

    /** 开启了「按营业时间自动开关店」的店铺，供定时任务遍历。 */
    List<Shop> findByAutoScheduleTrue();
}
