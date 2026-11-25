package com.collegeorder.account;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAddressRepository extends JpaRepository<UserAddress, Long> {

    List<UserAddress> findByAccountIdOrderByDefaultAddressDescIdDesc(Long accountId);

    Optional<UserAddress> findByIdAndAccountId(Long id, Long accountId);

    @Modifying
    @Query("update UserAddress a set a.defaultAddress = false where a.accountId = :accountId")
    void clearDefault(@Param("accountId") Long accountId);

    long countByAccountId(Long accountId);
}
