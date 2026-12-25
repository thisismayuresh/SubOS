package com.subos.lottery.coupon.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.lottery.coupon.entity.Coupon;

public interface CouponRepository extends JpaRepository<Coupon, UUID>, JpaSpecificationExecutor<Coupon> {

    Optional<Coupon> findByProjectIdAndCodeAndDeletedAtIsNull(UUID projectId, String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c
              from Coupon c
             where c.projectId = :projectId
               and c.code = :code
               and c.deletedAt is null
            """)
    Optional<Coupon> findByProjectIdAndCodeForUpdate(@Param("projectId") UUID projectId, @Param("code") String code);

    boolean existsByProjectIdAndCodeAndDeletedAtIsNull(UUID projectId, String code);

    boolean existsByProjectIdAndCodeAndDeletedAtIsNullAndIdNot(UUID projectId, String code, UUID id);
}
