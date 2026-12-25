package com.subos.plans.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.subos.entity.Charge;

public interface ChargeRepository extends JpaRepository<Charge, UUID> {

    boolean existsByBillableMetricId(UUID billableMetricId);

    @EntityGraph(attributePaths = {"billableMetric"})
    Optional<Charge> findByPlanIdAndBillableMetricCode(UUID planId, String billableMetricCode);

    @EntityGraph(attributePaths = {"billableMetric"})
    List<Charge> findAllByPlanId(UUID planId);

    @EntityGraph(attributePaths = {"billableMetric"})
    @Query("""
            select c
              from Charge c
             where c.plan.projectId = :projectId
               and c.billableMetric.code = :metricCode
             order by c.createdAt asc
            """)
    List<Charge> findAllByProjectIdAndMetricCode(
            @Param("projectId") UUID projectId,
            @Param("metricCode") String metricCode
    );
}
