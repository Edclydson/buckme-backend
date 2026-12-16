package com.buckme.transaction;

import com.buckme.account.Account;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pending_transactions")
public class PendingTransaction {

    public enum Status {
        PENDING,
        CLAIMED,
        DECLINED
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(name = "sender_name", nullable = false, length = 120)
    private String senderName;

    @Column(name = "sender_tag", nullable = false, length = 60)
    private String senderTag;

    @Column(name = "sender_avatar_color", nullable = false, length = 32)
    private String senderAvatarColor;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 240)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected PendingTransaction() {
    }

    public PendingTransaction(
            UUID id,
            Account account,
            String senderName,
            String senderTag,
            String senderAvatarColor,
            BigDecimal amount,
            String description,
            Instant createdAt
    ) {
        this.id = id;
        this.account = account;
        this.senderName = senderName;
        this.senderTag = senderTag;
        this.senderAvatarColor = senderAvatarColor;
        this.amount = amount;
        this.description = description;
        this.status = Status.PENDING;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public Account getAccount() { return account; }
    public String getSenderName() { return senderName; }
    public String getSenderTag() { return senderTag; }
    public String getSenderAvatarColor() { return senderAvatarColor; }
    public BigDecimal getAmount() { return amount; }
    public String getDescription() { return description; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }

    public void markClaimed() {
        this.status = Status.CLAIMED;
        this.resolvedAt = Instant.now();
    }

    public void markDeclined() {
        this.status = Status.DECLINED;
        this.resolvedAt = Instant.now();
    }
}
