package com.buckme.account;

import java.math.BigDecimal;

public enum AccountTier {
    STARTER(
            "Chapter 1 · Starter",
            new BigDecimal("15000.00"),
            new BigDecimal("0.00"),
            "Basic Leonida Checking"
    ),
    HUSTLER(
            "Chapter 2 · Hustler",
            new BigDecimal("100000.00"),
            new BigDecimal("10000.00"),
            "10% RydeMe Perk & Higher Caps"
    ),
    VICE_VIP(
            "Chapter 3 · Vice VIP",
            new BigDecimal("500000.00"),
            new BigDecimal("50000.00"),
            "Priority Vice Clearing & Zero ATM Fees"
    ),
    PREMIUM_BLACK(
            "Chapter 4 · BuckMe Black",
            new BigDecimal("2000000.00"),
            new BigDecimal("250000.00"),
            "BuckMe Black Card & $2M Max Cap"
    );

    private final String label;
    private final BigDecimal checkingLimit;
    private final BigDecimal requiredSavings;
    private final String perk;

    AccountTier(String label, BigDecimal checkingLimit, BigDecimal requiredSavings, String perk) {
        this.label = label;
        this.checkingLimit = checkingLimit;
        this.requiredSavings = requiredSavings;
        this.perk = perk;
    }

    public String getLabel() { return label; }
    public BigDecimal getCheckingLimit() { return checkingLimit; }
    public BigDecimal getRequiredSavings() { return requiredSavings; }
    public String getPerk() { return perk; }

    public static AccountTier fromSavings(BigDecimal savingsBalance) {
        if (savingsBalance.compareTo(PREMIUM_BLACK.requiredSavings) >= 0) {
            return PREMIUM_BLACK;
        }
        if (savingsBalance.compareTo(VICE_VIP.requiredSavings) >= 0) {
            return VICE_VIP;
        }
        if (savingsBalance.compareTo(HUSTLER.requiredSavings) >= 0) {
            return HUSTLER;
        }
        return STARTER;
    }

    public AccountTier nextTier() {
        return switch (this) {
            case STARTER -> HUSTLER;
            case HUSTLER -> VICE_VIP;
            case VICE_VIP -> PREMIUM_BLACK;
            case PREMIUM_BLACK -> null;
        };
    }
}
