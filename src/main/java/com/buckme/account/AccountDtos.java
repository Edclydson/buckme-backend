package com.buckme.account;

import java.math.BigDecimal;
import java.util.UUID;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record AccountSummaryResponse(
            UUID accountId,
            String accountNumber,
            String fullName,
            String email,
            String buckTag,
            String avatarColor,
            BigDecimal checkingBalance,
            BigDecimal checkingLimit,
            BigDecimal savingsBalance,
            boolean savingsLocked,
            BigDecimal pocketCash,
            BigDecimal pocketCashLimit,
            String tier,
            String tierLabel,
            String tierPerk,
            String nextTier,
            String nextTierLabel,
            BigDecimal nextTierRequiredSavings
    ) {}

    public record RecipientLookupResponse(
            String fullName,
            String buckTag,
            String avatarColor,
            String tierLabel
    ) {}

    public record UpdateSavingsLockRequest(boolean locked) {}
}
