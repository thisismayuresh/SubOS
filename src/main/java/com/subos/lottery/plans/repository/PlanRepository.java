package com.subos.lottery.plans.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import com.subos.lottery.plans.entity.Plan;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    @EntityGraph(attributePaths = {"charges", "charges.billableMetric"})
    List<Plan> findAllByProjectIdOrderBySortOrderAsc(UUID projectId);

    Optional<Plan> findByProjectIdAndCode(UUID projectId, String code);

    Optional<Plan> findByIdAndProjectId(UUID id, UUID projectId);

    @EntityGraph(attributePaths = {"charges", "charges.billableMetric"})
    @Query("select p from Plan p where p.id = :id and p.projectId = :projectId")
    Optional<Plan> findDetailedByIdAndProjectId(UUID id, UUID projectId);

    @EntityGraph(attributePaths = {"charges", "charges.billableMetric"})
    @Query("select p from Plan p where p.projectId = :projectId and p.code = :code")
    Optional<Plan> findDetailedByProjectIdAndCode(UUID projectId, String code);

    @EntityGraph(attributePaths = {"charges", "charges.billableMetric"})
    @Query("select p from Plan p where p.projectId = :projectId and p.isDefault = true")
    Optional<Plan> findDefaultDetailed(UUID projectId);

    @EntityGraph(attributePaths = {"charges", "charges.billableMetric"})
    @Query("select p from Plan p where p.id in :ids")
    List<Plan> findDetailedByIds(List<UUID> ids);

    boolean existsByProjectIdAndCode(UUID projectId, String code);

    boolean existsByProjectIdAndCodeAndIdNot(UUID projectId, String code, UUID id);

    long countByProjectId(UUID projectId);

    @Modifying
    @Query("update Plan p set p.isDefault = false where p.projectId = :projectId and p.isDefault = true")
    void clearDefaultFlags(UUID projectId);

    @Modifying
    @Query("""
            update Plan p
               set p.isDefault = false
             where p.projectId = :projectId
               and p.isDefault = true
               and p.id <> :keepPlanId
            """)
    void clearDefaultFlagsExcept(UUID projectId, UUID keepPlanId);
}
