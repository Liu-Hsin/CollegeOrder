package com.collegeorder.catalog;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DishRepository extends JpaRepository<Dish, Long> {

    List<Dish> findByShopIdOrderByIdAsc(Long shopId);

    Optional<Dish> findByIdAndShopId(Long id, Long shopId);

    @Modifying
    @Query("update Dish d set d.stock = d.stock - :qty, d.salesCount = d.salesCount + :qty "
            + "where d.id = :id and d.stock >= :qty")
    int deductStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying
    @Query("update Dish d set d.stock = d.stock + :qty, d.salesCount = d.salesCount - :qty where d.id = :id")
    int restoreStock(@Param("id") Long id, @Param("qty") int qty);
}
