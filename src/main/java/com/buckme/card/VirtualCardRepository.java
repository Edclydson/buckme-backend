package com.buckme.card;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VirtualCardRepository extends JpaRepository<VirtualCard, UUID> {
    Optional<VirtualCard> findByAccountId(UUID accountId);
}
