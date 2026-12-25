package com.subos.coupon.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.entity.CouponRedemption;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {

    boolean existsByProjectIdAndCouponIdAndCustomerId(UUID projectId, UUID couponId, UUID customerId);

    long countByProjectIdAndCouponId(UUID projectId, UUID couponId);
}
