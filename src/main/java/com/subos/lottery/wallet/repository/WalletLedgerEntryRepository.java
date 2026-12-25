package com.subos.lottery.wallet.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.wallet.entity.WalletLedgerEntry;

public interface WalletLedgerEntryRepository extends JpaRepository<WalletLedgerEntry, UUID> {

    Optional<WalletLedgerEntry> findByProjectIdAndIdempotencyKey(UUID projectId, String idempotencyKey);

    Page<WalletLedgerEntry> findByProjectIdAndCustomerIdOrderByCreatedAtDesc(
            UUID projectId,
            UUID customerId,
            Pageable pageable
    );
}
