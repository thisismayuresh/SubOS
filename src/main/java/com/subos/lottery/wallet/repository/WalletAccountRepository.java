package com.subos.lottery.wallet.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import com.subos.lottery.wallet.entity.WalletAccount;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {

    Optional<WalletAccount> findByProjectIdAndCustomerId(UUID projectId, UUID customerId);

    boolean existsByProjectIdAndCustomerId(UUID projectId, UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select w
              from WalletAccount w
             where w.projectId = :projectId
               and w.customerId = :customerId
            """)
    Optional<WalletAccount> findByProjectIdAndCustomerIdForUpdate(
            @Param("projectId") UUID projectId,
            @Param("customerId") UUID customerId
    );
}
