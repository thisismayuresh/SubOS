package com.subos.coupon.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.entity.CouponRedemption;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {

    boolean existsByProjectIdAndCouponIdAndUserId(UUID projectId, UUID couponId, UUID userId);

    long countByProjectIdAndCouponId(UUID projectId, UUID couponId);
}
