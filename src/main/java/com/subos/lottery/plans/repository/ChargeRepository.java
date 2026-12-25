package com.subos.lottery.plans.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.plans.entity.Charge;

public interface ChargeRepository extends JpaRepository<Charge, UUID> {

    boolean existsByBillableMetricId(UUID billableMetricId);

    @EntityGraph(attributePaths = {"billableMetric"})
    Optional<Charge> findByPlanIdAndBillableMetricCode(UUID planId, String billableMetricCode);

    @EntityGraph(attributePaths = {"billableMetric"})
    List<Charge> findAllByPlanId(UUID planId);
}
