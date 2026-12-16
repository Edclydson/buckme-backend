package com.buckme.card;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public final class CardDtos {

    private CardDtos() {
    }

    public record VirtualCardResponse(
            UUID id,
            String holderName,
            String cardNumber,
            String maskedNumber,
            String cvv,
            int expiryMonth,
            int expiryYear,
            BigDecimal spendingLimit,
            boolean frozen,
            boolean blackCard,
            String tierLabel
    ) {}

    public record UpdateCardFreezeRequest(boolean frozen) {}

    public record UpdateCardLimitRequest(
            @NotNull @DecimalMin("100.00") @DecimalMax("2000000.00") BigDecimal spendingLimit
    ) {}
}
