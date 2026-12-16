package com.buckme.transaction;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PendingTransactionRepository extends JpaRepository<PendingTransaction, UUID> {
    List<PendingTransaction> findByAccountIdAndStatusOrderByCreatedAtDesc(UUID accountId, PendingTransaction.Status status);
    Optional<PendingTransaction> findByIdAndAccountId(UUID id, UUID accountId);
}
