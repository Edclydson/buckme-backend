package com.buckme.transaction;

import com.buckme.account.Account;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    private UUID id;

    @Column(name = "idempotency_key", unique = true, length = 120)
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counterparty_account_id")
    private Account counterpartyAccount;

    @Column(name = "counterparty_tag", length = 60)
    private String counterpartyTag;

    @Column(name = "counterparty_name", length = 120)
    private String counterpartyName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TransactionDirection direction;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(length = 240)
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    public Transaction(
            UUID id,
            String idempotencyKey,
            Account account,
            Account counterpartyAccount,
            String counterpartyTag,
            String counterpartyName,
            TransactionType type,
            TransactionDirection direction,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String description,
            Instant createdAt
    ) {
        this.id = id;
        this.idempotencyKey = idempotencyKey;
        this.account = account;
        this.counterpartyAccount = counterpartyAccount;
        this.counterpartyTag = counterpartyTag;
        this.counterpartyName = counterpartyName;
        this.type = type;
        this.direction = direction;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.description = description;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Account getAccount() { return account; }
    public Account getCounterpartyAccount() { return counterpartyAccount; }
    public String getCounterpartyTag() { return counterpartyTag; }
    public String getCounterpartyName() { return counterpartyName; }
    public TransactionType getType() { return type; }
    public TransactionDirection getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
