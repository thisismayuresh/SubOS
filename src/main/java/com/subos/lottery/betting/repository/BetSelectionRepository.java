package com.subos.lottery.betting.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.lottery.betting.entity.BetSelection;

public interface BetSelectionRepository extends JpaRepository<BetSelection, UUID> {

    List<BetSelection> findAllByMarketIdOrderByIdAsc(UUID marketId);

    List<BetSelection> findAllByMarketIdInOrderByMarketIdAscIdAsc(Collection<UUID> marketIds);

    Optional<BetSelection> findByIdAndMarketId(UUID id, UUID marketId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from BetSelection s where s.id = :id")
    Optional<BetSelection> findByIdForUpdate(@Param("id") UUID id);
}
