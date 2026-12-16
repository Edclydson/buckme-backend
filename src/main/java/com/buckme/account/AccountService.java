package com.buckme.account;

import com.buckme.auth.AuthService;
import com.buckme.common.BuckMeException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AccountService {

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public AccountDtos.AccountSummaryResponse getMyAccount(UUID userId) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        return toSummary(account);
    }

    @Transactional(readOnly = true)
    public AccountDtos.RecipientLookupResponse lookupRecipient(String rawIdentifier) {
        String cleaned = AuthService.sanitizeTag(rawIdentifier);
        Account account = accountRepository.findByUserBuckTagOrEmail(cleaned)
                .or(() -> accountRepository.findByUserBuckTagOrEmail(rawIdentifier.trim()))
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "RECIPIENT_NOT_FOUND", "No Leonida citizen found with that BuckTag or email."));
        return new AccountDtos.RecipientLookupResponse(
                account.getUser().getFullName(),
                account.getUser().getBuckTag(),
                account.getUser().getAvatarColor(),
                account.getTier().getLabel()
        );
    }

    @Transactional
    public AccountDtos.AccountSummaryResponse updateSavingsLock(UUID userId, boolean locked) {
        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        account.setSavingsLocked(locked);
        return toSummary(account);
    }

    public static AccountDtos.AccountSummaryResponse toSummary(Account account) {
        AccountTier current = account.getTier();
        AccountTier next = current.nextTier();
        return new AccountDtos.AccountSummaryResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getUser().getFullName(),
                account.getUser().getEmail(),
                account.getUser().getBuckTag(),
                account.getUser().getAvatarColor(),
                account.getCheckingBalance(),
                current.getCheckingLimit(),
                account.getSavingsBalance(),
                account.isSavingsLocked(),
                account.getPocketCash(),
                Account.POCKET_CASH_LIMIT,
                current.name(),
                current.getLabel(),
                current.getPerk(),
                next != null ? next.name() : null,
                next != null ? next.getLabel() : null,
                next != null ? next.getRequiredSavings() : null
        );
    }
}
