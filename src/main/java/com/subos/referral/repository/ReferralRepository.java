package com.subos.referral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.subos.entity.Referral;

public interface ReferralRepository extends JpaRepository<Referral, UUID> {

    Optional<Referral> findByProjectIdAndRefereeUserId(UUID projectId, UUID refereeUserId);

    boolean existsByProjectIdAndRefereeUserId(UUID projectId, UUID refereeUserId);

    long countByProjectIdAndReferrerUserId(UUID projectId, UUID referrerUserId);

    Page<Referral> findAllByProjectIdAndReferrerUserIdOrderByCreatedAtDesc(
            UUID projectId,
            UUID referrerUserId,
            Pageable pageable);
}
