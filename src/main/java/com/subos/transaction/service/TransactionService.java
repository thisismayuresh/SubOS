package com.subos.transaction.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.subos.common.api.OffsetPageRequest;
import com.subos.common.api.PageResponse;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.entity.User;
import com.subos.user.repository.UserRepository;
import com.subos.transaction.dto.TransactionDtos.TransactionResponse;
import com.subos.entity.Transaction;
import com.subos.transaction.repository.TransactionRepository;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;

    public TransactionService(
            TransactionRepository transactionRepository,
            UserRepository userRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID projectId, UUID transactionId) {
        Transaction transaction = transactionRepository.findByIdAndProjectId(transactionId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
        return TransactionResponse.from(transaction);
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> getUserHistory(
            UUID projectId,
            String externalId,
            int offset,
            int limit
    ) {
        User user = userRepository.getByProjectIdAndExternalId(projectId, externalId);
        Page<Transaction> page = transactionRepository.findAllByProjectIdAndUserIdOrderByCreatedAtDesc(
                projectId,
                user.getId(),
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
