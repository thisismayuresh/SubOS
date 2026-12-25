package com.subos.lottery.coupon.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.coupon.entity.CouponRedemption;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {

    boolean existsByProjectIdAndCouponIdAndCustomerId(UUID projectId, UUID couponId, UUID customerId);

    long countByProjectIdAndCouponId(UUID projectId, UUID couponId);
}
