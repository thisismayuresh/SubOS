package com.subos.lottery.customer.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.entity.Customer;

public interface CustomerRepository extends JpaRepository<Customer, UUID>, JpaSpecificationExecutor<Customer> {

    Optional<Customer> findByProjectIdAndExternalId(UUID projectId, String externalId);

    default Customer getByProjectIdAndExternalId(UUID projectId, String externalId) {
        return findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
    }

    Optional<Customer> findByIdAndProjectId(UUID id, UUID projectId);

    default Customer getByIdAndProjectId(UUID id, UUID projectId) {
        return findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.projectId = :projectId and c.externalId = :externalId")
    Optional<Customer> findByProjectIdAndExternalIdForUpdate(
            @Param("projectId") UUID projectId,
            @Param("externalId") String externalId
    );

    default Customer getByProjectIdAndExternalIdForUpdate(UUID projectId, String externalId) {
        return findByProjectIdAndExternalIdForUpdate(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id and c.projectId = :projectId")
    Optional<Customer> findByIdAndProjectIdForUpdate(
            @Param("id") UUID id,
            @Param("projectId") UUID projectId
    );

    default Customer getByIdAndProjectIdForUpdate(UUID id, UUID projectId) {
        return findByIdAndProjectIdForUpdate(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
    }

    Optional<Customer> findByProjectIdAndReferralCode(UUID projectId, String referralCode);

    Optional<Customer> findByProjectIdAndEmail(UUID projectId, String email);

    boolean existsByProjectIdAndExternalId(UUID projectId, String externalId);

    boolean existsByProjectIdAndEmail(UUID projectId, String email);

    boolean existsByProjectIdAndEmailAndIdNot(UUID projectId, String email, UUID id);

    boolean existsByProjectIdAndReferralCode(UUID projectId, String referralCode);

    Page<Customer> findAllByProjectId(UUID projectId, Pageable pageable);
}
