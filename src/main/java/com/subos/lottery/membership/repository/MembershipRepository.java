package com.subos.lottery.membership.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.lottery.membership.entity.Membership;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    Optional<Membership> findFirstByProjectIdAndCustomerIdAndActiveTrueOrderBySortOrderDesc(
            UUID projectId,
            UUID customerId
    );

    Optional<Membership> findFirstByProjectIdAndCustomerIdOrderBySortOrderDesc(UUID projectId, UUID customerId);

    List<Membership> findAllByProjectIdAndCustomerIdOrderBySortOrderDesc(UUID projectId, UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select m
              from Membership m
             where m.projectId = :projectId
               and m.customerId = :customerId
               and m.active = true
             order by m.sortOrder desc
            """)
    List<Membership> findActiveForUpdate(@Param("projectId") UUID projectId, @Param("customerId") UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Membership m where m.id = :id")
    Optional<Membership> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByPlanIdAndActiveTrue(UUID planId);

    boolean existsByPlanId(UUID planId);

    boolean existsByProjectIdAndCustomerIdAndActiveTrue(UUID projectId, UUID customerId);

    List<Membership> findAllByProjectIdAndActiveTrueOrderByExpiryDateAsc(UUID projectId);

    Page<Membership> findByActiveTrueAndExpiryDateLessThanEqual(LocalDate date, Pageable pageable);

    @Query(
            value = """
                    select m.*
                      from memberships m
                      join plans p on p.id = m.plan_id
                     where m.is_active = true
                       and (
                           (m.canceled_on is not null and m.expiry_date < :today)
                           or (m.canceled_on is null
                               and m.expiry_date + cast(p.due_days as integer) < :today)
                       )
                     order by m.expiry_date asc
                     limit 100
                    """,
            nativeQuery = true
    )
    List<Membership> findExpiredCandidates(@Param("today") LocalDate today);
}
