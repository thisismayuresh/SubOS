package com.subos.lottery.referral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.referral.entity.Referral;

public interface ReferralRepository extends JpaRepository<Referral, UUID> {

    Optional<Referral> findByProjectIdAndRefereeCustomerId(UUID projectId, UUID refereeCustomerId);

    boolean existsByProjectIdAndRefereeCustomerId(UUID projectId, UUID refereeCustomerId);

    long countByProjectIdAndReferrerCustomerId(UUID projectId, UUID referrerCustomerId);

    Page<Referral> findAllByProjectIdAndReferrerCustomerIdOrderByCreatedAtDesc(
            UUID projectId,
            UUID referrerCustomerId,
            Pageable pageable
    );
}
