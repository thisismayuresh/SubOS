package com.subos.wallet.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.entity.WalletAccount;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {

    Optional<WalletAccount> findByProjectIdAndUserId(UUID projectId, UUID userId);

    boolean existsByProjectIdAndUserId(UUID projectId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select w
              from WalletAccount w
             where w.projectId = :projectId
               and w.userId = :userId
            """)
    Optional<WalletAccount> findByProjectIdAndUserIdForUpdate(
            @Param("projectId") UUID projectId,
            @Param("userId") UUID userId
    );
}
