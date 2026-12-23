package com.buckme.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    @Query("SELECT a FROM Account a JOIN FETCH a.user WHERE a.user.id = :userId")
    Optional<Account> findByUserIdWithUser(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a JOIN FETCH a.user WHERE a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a JOIN FETCH a.user WHERE a.user.id = :userId")
    Optional<Account> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Query("SELECT a FROM Account a JOIN FETCH a.user WHERE LOWER(a.user.buckTag) = LOWER(:identifier) OR LOWER(a.user.email) = LOWER(:identifier)")
    Optional<Account> findByUserBuckTagOrEmail(@Param("identifier") String identifier);

    // Id-only lookups: loading the entity before locking it would leave a stale version in the persistence context
    @Query("SELECT a.id FROM Account a WHERE a.user.id = :userId")
    Optional<UUID> findIdByUserId(@Param("userId") UUID userId);

    @Query("SELECT a.id FROM Account a WHERE LOWER(a.user.buckTag) = LOWER(:identifier) OR LOWER(a.user.email) = LOWER(:identifier)")
    Optional<UUID> findIdByUserBuckTagOrEmail(@Param("identifier") String identifier);
}
