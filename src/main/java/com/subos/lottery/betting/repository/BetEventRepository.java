package com.subos.lottery.betting.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.lottery.betting.entity.BetEvent;
import com.subos.lottery.betting.enums.BetEventStatus;

public interface BetEventRepository extends JpaRepository<BetEvent, UUID> {

    Page<BetEvent> findAllByProjectId(UUID projectId, Pageable pageable);

    Page<BetEvent> findAllByProjectIdAndStatus(UUID projectId, BetEventStatus status, Pageable pageable);

    Optional<BetEvent> findByIdAndProjectId(UUID id, UUID projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from BetEvent e where e.id = :id and e.projectId = :projectId")
    Optional<BetEvent> findForUpdate(@Param("id") UUID id, @Param("projectId") UUID projectId);

    Page<BetEvent> findAllByStatusAndStartsAtLessThanEqualOrderByStartsAtAsc(
            BetEventStatus status,
            Instant startsAt,
            Pageable pageable
    );
}
