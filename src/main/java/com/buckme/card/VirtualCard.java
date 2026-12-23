package com.buckme.card;

import com.buckme.account.Account;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "virtual_cards")
public class VirtualCard {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true)
    private Account account;

    @Column(name = "holder_name", nullable = false, length = 120)
    private String holderName;

    @Column(name = "card_number", nullable = false, unique = true, length = 19)
    private String cardNumber;

    @Column(nullable = false, length = 4)
    private String cvv;

    @Column(name = "expiry_month", nullable = false)
    private int expiryMonth;

    @Column(name = "expiry_year", nullable = false)
    private int expiryYear;

    @Column(name = "spending_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal spendingLimit;

    @Column(nullable = false)
    private boolean frozen;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected VirtualCard() {
    }

    public VirtualCard(
            UUID id,
            Account account,
            String holderName,
            String cardNumber,
            String cvv,
            int expiryMonth,
            int expiryYear,
            BigDecimal spendingLimit,
            boolean frozen,
            Instant createdAt
    ) {
        this.id = id;
        this.account = account;
        this.holderName = holderName;
        this.cardNumber = cardNumber;
        this.cvv = cvv;
        this.expiryMonth = expiryMonth;
        this.expiryYear = expiryYear;
        this.spendingLimit = spendingLimit;
        this.frozen = frozen;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public Account getAccount() { return account; }
    public String getHolderName() { return holderName; }
    public String getCardNumber() { return cardNumber; }
    public String getCvv() { return cvv; }
    public int getExpiryMonth() { return expiryMonth; }
    public int getExpiryYear() { return expiryYear; }
    public BigDecimal getSpendingLimit() { return spendingLimit; }
    public boolean isFrozen() { return frozen; }
    public Instant getCreatedAt() { return createdAt; }

    public void setSpendingLimit(BigDecimal spendingLimit) { this.spendingLimit = spendingLimit; }
    public void setFrozen(boolean frozen) { this.frozen = frozen; }
    public void setCvv(String cvv) { this.cvv = cvv; }
}
