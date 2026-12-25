package com.subos.lottery.betting.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.betting.entity.Bet;
import com.subos.lottery.betting.enums.BetStatus;

public interface BetRepository extends JpaRepository<Bet, UUID> {

    Optional<Bet> findByProjectIdAndIdempotencyKey(UUID projectId, String idempotencyKey);

    Optional<Bet> findByProjectIdAndId(UUID projectId, UUID id);

    Page<Bet> findAllByProjectIdAndCustomerId(UUID projectId, UUID customerId, Pageable pageable);

    List<Bet> findAllByProjectIdAndEventIdAndStatusOrderByCreatedAtAsc(
            UUID projectId,
            UUID eventId,
            BetStatus status
    );

    long countByProjectIdAndCustomerIdAndStatus(UUID projectId, UUID customerId, BetStatus status);
}
