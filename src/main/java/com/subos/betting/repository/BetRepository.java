package com.subos.betting.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.entity.Bet;
import com.subos.betting.enums.BetStatus;

public interface BetRepository extends JpaRepository<Bet, UUID> {

    Optional<Bet> findByProjectIdAndIdempotencyKey(UUID projectId, String idempotencyKey);

    Optional<Bet> findByProjectIdAndId(UUID projectId, UUID id);

    Page<Bet> findAllByProjectIdAndUserId(UUID projectId, UUID userId, Pageable pageable);

    List<Bet> findAllByProjectIdAndEventIdAndStatusOrderByCreatedAtAsc(
            UUID projectId,
            UUID eventId,
            BetStatus status
    );

    long countByProjectIdAndUserIdAndStatus(UUID projectId, UUID userId, BetStatus status);
}
