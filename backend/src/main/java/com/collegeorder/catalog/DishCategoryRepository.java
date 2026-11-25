package com.collegeorder.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DishCategoryRepository extends JpaRepository<DishCategory, Long> {

    List<DishCategory> findByShopIdOrderBySortOrderAscIdAsc(Long shopId);

    List<DishCategory> findByShopIdIn(List<Long> shopIds);
}
