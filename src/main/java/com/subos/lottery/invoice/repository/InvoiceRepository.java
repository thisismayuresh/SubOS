package com.subos.lottery.invoice.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.invoice.entity.Invoice;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    Optional<Invoice> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<Invoice> findByTransactionIdAndProjectId(UUID transactionId, UUID projectId);

    Optional<Invoice> findByProjectIdAndInvoiceNumber(UUID projectId, String invoiceNumber);

    Page<Invoice> findAllByProjectIdAndCustomerIdOrderByIssuedDateDescCreatedAtDesc(
            UUID projectId,
            UUID customerId,
            Pageable pageable
    );
}
