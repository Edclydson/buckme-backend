package com.buckme.account;

import com.buckme.user.User;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {

    public static final BigDecimal POCKET_CASH_LIMIT = new BigDecimal("20000.00");

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "account_number", nullable = false, unique = true, length = 20)
    private String accountNumber;

    @Column(name = "checking_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal checkingBalance;

    @Column(name = "savings_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal savingsBalance;

    @Column(name = "pocket_cash", nullable = false, precision = 19, scale = 2)
    private BigDecimal pocketCash;

    @Column(name = "savings_locked", nullable = false)
    private boolean savingsLocked;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AccountTier tier;

    @Version
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
    }

    public Account(
            UUID id,
            User user,
            String accountNumber,
            BigDecimal checkingBalance,
            BigDecimal savingsBalance,
            BigDecimal pocketCash,
            boolean savingsLocked,
            Instant updatedAt
    ) {
        this.id = id;
        this.user = user;
        this.accountNumber = accountNumber;
        this.checkingBalance = checkingBalance;
        this.savingsBalance = savingsBalance;
        this.pocketCash = pocketCash;
        this.savingsLocked = savingsLocked;
        this.tier = AccountTier.fromSavings(savingsBalance);
        this.updatedAt = updatedAt;
    }

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public String getAccountNumber() { return accountNumber; }
    public BigDecimal getCheckingBalance() { return checkingBalance; }
    public BigDecimal getSavingsBalance() { return savingsBalance; }
    public BigDecimal getPocketCash() { return pocketCash; }
    public boolean isSavingsLocked() { return savingsLocked; }
    public AccountTier getTier() { return tier; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setCheckingBalance(BigDecimal checkingBalance) {
        this.checkingBalance = checkingBalance;
        this.updatedAt = Instant.now();
    }

    public boolean updateSavingsAndRecalculateTier(BigDecimal newSavingsBalance) {
        AccountTier previous = this.tier;
        this.savingsBalance = newSavingsBalance;
        AccountTier computed = AccountTier.fromSavings(newSavingsBalance);
        if (computed.ordinal() > previous.ordinal()) {
            this.tier = computed;
            this.updatedAt = Instant.now();
            return true;
        }
        this.updatedAt = Instant.now();
        return false;
    }

    public void setPocketCash(BigDecimal pocketCash) {
        this.pocketCash = pocketCash;
        this.updatedAt = Instant.now();
    }

    public void setSavingsLocked(boolean savingsLocked) {
        this.savingsLocked = savingsLocked;
        this.updatedAt = Instant.now();
    }
}
