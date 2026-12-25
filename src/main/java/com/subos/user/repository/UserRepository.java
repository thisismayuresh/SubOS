package com.subos.user.repository;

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
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.entity.User;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByProjectIdAndExternalId(UUID projectId, String externalId);

    default User getByProjectIdAndExternalId(UUID projectId, String externalId) {
        return findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + externalId));
    }

    Optional<User> findByIdAndProjectId(UUID id, UUID projectId);

    default User getByIdAndProjectId(UUID id, UUID projectId) {
        return findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from User c where c.projectId = :projectId and c.externalId = :externalId")
    Optional<User> findByProjectIdAndExternalIdForUpdate(
            @Param("projectId") UUID projectId,
            @Param("externalId") String externalId
    );

    default User getByProjectIdAndExternalIdForUpdate(UUID projectId, String externalId) {
        return findByProjectIdAndExternalIdForUpdate(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + externalId));
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from User c where c.id = :id and c.projectId = :projectId")
    Optional<User> findByIdAndProjectIdForUpdate(
            @Param("id") UUID id,
            @Param("projectId") UUID projectId
    );

    default User getByIdAndProjectIdForUpdate(UUID id, UUID projectId) {
        return findByIdAndProjectIdForUpdate(id, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    Optional<User> findByProjectIdAndReferralCode(UUID projectId, String referralCode);

    Optional<User> findByProjectIdAndEmail(UUID projectId, String email);

    boolean existsByProjectIdAndExternalId(UUID projectId, String externalId);

    boolean existsByProjectIdAndEmail(UUID projectId, String email);

    boolean existsByProjectIdAndEmailAndIdNot(UUID projectId, String email, UUID id);

    boolean existsByProjectIdAndReferralCode(UUID projectId, String referralCode);

    Page<User> findAllByProjectId(UUID projectId, Pageable pageable);
}
