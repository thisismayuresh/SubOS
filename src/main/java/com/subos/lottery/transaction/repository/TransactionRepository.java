package com.subos.lottery.transaction.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.transaction.entity.Transaction;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByProjectIdAndIdempotencyKey(UUID projectId, String idempotencyKey);

    Optional<Transaction> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<Transaction> findByProjectIdAndTransactionCode(UUID projectId, String transactionCode);

    Page<Transaction> findAllByProjectIdAndCustomerIdOrderByCreatedAtDesc(
            UUID projectId,
            UUID customerId,
            Pageable pageable
    );
}
