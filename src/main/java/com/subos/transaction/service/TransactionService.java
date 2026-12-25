package com.subos.transaction.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.subos.common.api.OffsetPageRequest;
import com.subos.common.api.PageResponse;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.entity.Customer;
import com.subos.customer.repository.CustomerRepository;
import com.subos.transaction.dto.TransactionDtos.TransactionResponse;
import com.subos.entity.Transaction;
import com.subos.transaction.repository.TransactionRepository;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final CustomerRepository customerRepository;

    public TransactionService(
            TransactionRepository transactionRepository,
            CustomerRepository customerRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID projectId, UUID transactionId) {
        Transaction transaction = transactionRepository.findByIdAndProjectId(transactionId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
        return TransactionResponse.from(transaction);
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> getCustomerHistory(
            UUID projectId,
            String externalId,
            int offset,
            int limit
    ) {
        Customer customer = customerRepository.getByProjectIdAndExternalId(projectId, externalId);
        Page<Transaction> page = transactionRepository.findAllByProjectIdAndCustomerIdOrderByCreatedAtDesc(
                projectId,
                customer.getId(),
                OffsetPageRequest.of(offset, limit)
        );
        return PageResponse.of(
                page.getContent().stream().map(TransactionResponse::from).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }
}
