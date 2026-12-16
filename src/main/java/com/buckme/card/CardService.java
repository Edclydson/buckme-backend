package com.buckme.card;

import com.buckme.account.Account;
import com.buckme.account.AccountRepository;
import com.buckme.account.AccountTier;
import com.buckme.common.BuckMeException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.UUID;

@Service
public class CardService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final VirtualCardRepository cardRepository;

    public CardService(AccountRepository accountRepository, VirtualCardRepository cardRepository) {
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
    }

    @Transactional(readOnly = true)
    public CardDtos.VirtualCardResponse getMyCard(UUID userId) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        VirtualCard card = cardRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Virtual card not found."));
        return toResponse(card, account);
    }

    @Transactional
    public CardDtos.VirtualCardResponse setFrozen(UUID userId, boolean frozen) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        VirtualCard card = cardRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Virtual card not found."));
        card.setFrozen(frozen);
        return toResponse(card, account);
    }

    @Transactional
    public CardDtos.VirtualCardResponse updateLimit(UUID userId, BigDecimal newLimit) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        if (newLimit.compareTo(account.getTier().getCheckingLimit()) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "CARD_LIMIT_EXCEEDS_TIER",
                    "Card limit cannot exceed your current tier checking cap ($" + account.getTier().getCheckingLimit() + ")."
            );
        }
        VirtualCard card = cardRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Virtual card not found."));
        card.setSpendingLimit(newLimit);
        return toResponse(card, account);
    }

    @Transactional
    public CardDtos.VirtualCardResponse rotateCvv(UUID userId) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        VirtualCard card = cardRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Virtual card not found."));
        card.setCvv(String.format("%03d", RANDOM.nextInt(1000)));
        return toResponse(card, account);
    }

    private CardDtos.VirtualCardResponse toResponse(VirtualCard card, Account account) {
        String raw = card.getCardNumber();
        String last4 = raw.length() >= 4 ? raw.substring(raw.length() - 4) : raw;
        return new CardDtos.VirtualCardResponse(
                card.getId(),
                card.getHolderName(),
                raw,
                "4690 •••• •••• " + last4,
                card.getCvv(),
                card.getExpiryMonth(),
                card.getExpiryYear(),
                card.getSpendingLimit(),
                card.isFrozen(),
                account.getTier() == AccountTier.PREMIUM_BLACK,
                account.getTier().getLabel()
        );
    }
}
