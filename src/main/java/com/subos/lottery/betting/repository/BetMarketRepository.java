package com.subos.lottery.betting.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.betting.entity.BetMarket;

public interface BetMarketRepository extends JpaRepository<BetMarket, UUID> {

    List<BetMarket> findAllByEventIdOrderBySortOrderAscIdAsc(UUID eventId);

    boolean existsByIdAndEventId(UUID id, UUID eventId);
}
