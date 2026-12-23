package com.buckme.transaction;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PendingTransactionRepository extends JpaRepository<PendingTransaction, UUID> {
    List<PendingTransaction> findByAccountIdAndStatusOrderByCreatedAtDesc(UUID accountId, PendingTransaction.Status status);
    Optional<PendingTransaction> findByIdAndAccountId(UUID id, UUID accountId);

    boolean existsByOriginTransactionId(UUID originTransactionId);

    @Query("SELECT p FROM PendingTransaction p JOIN FETCH p.account a JOIN FETCH a.user "
            + "WHERE p.originTransaction.account.id = :senderAccountId AND p.kind = com.buckme.transaction.PendingTransaction.Kind.TRANSFER "
            + "AND p.status = com.buckme.transaction.PendingTransaction.Status.PENDING ORDER BY p.createdAt DESC")
    List<PendingTransaction> findOpenSentBy(@Param("senderAccountId") UUID senderAccountId);

    // Ids only, so both accounts can be locked in order before any entity is loaded
    @Query("SELECT p.originTransaction.account.id FROM PendingTransaction p WHERE p.id = :id AND p.account.id = :accountId")
    Optional<UUID> findSenderAccountId(@Param("id") UUID id, @Param("accountId") UUID accountId);

    @Query("SELECT p.account.id FROM PendingTransaction p WHERE p.id = :id AND p.originTransaction.account.id = :senderAccountId "
            + "AND p.kind = com.buckme.transaction.PendingTransaction.Kind.TRANSFER")
    Optional<UUID> findRecipientAccountId(@Param("id") UUID id, @Param("senderAccountId") UUID senderAccountId);
}
