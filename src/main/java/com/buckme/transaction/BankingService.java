package com.buckme.transaction;

import com.buckme.account.Account;
import com.buckme.account.AccountDtos;
import com.buckme.account.AccountRepository;
import com.buckme.account.AccountService;
import com.buckme.auth.AuthService;
import com.buckme.common.BuckMeException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class BankingService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final PendingTransactionRepository pendingRepository;

    public BankingService(
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            PendingTransactionRepository pendingRepository
    ) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.pendingRepository = pendingRepository;
    }

    @Transactional
    public TransactionDtos.OperationResultResponse transferBuckPix(
            UUID senderUserId,
            TransactionDtos.TransferRequest request,
            String idempotencyKey
    ) {
        BigDecimal amount = normalizeAmount(request.amount());
        String cleanKey = normalizeIdempotencyKey(idempotencyKey, senderUserId);

        if (cleanKey != null) {
            Optional<Transaction> existing = transactionRepository.findByIdempotencyKey(cleanKey);
            if (existing.isPresent()) {
                Account senderAcc = accountRepository.findByUserIdWithUser(senderUserId)
                        .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
                return new TransactionDtos.OperationResultResponse(toItem(existing.get()), AccountService.toSummary(senderAcc), false, "transfer");
            }
        }

        Account senderRef = accountRepository.findByUserIdWithUser(senderUserId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        String recipientInput = request.recipient().trim();
        String cleanedTag = AuthService.sanitizeTag(recipientInput);
        Account recipientRef = accountRepository.findByUserBuckTagOrEmail(cleanedTag)
                .or(() -> accountRepository.findByUserBuckTagOrEmail(recipientInput))
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "RECIPIENT_NOT_FOUND", "No BuckMe user found for '" + recipientInput + "'."));

        if (senderRef.getId().equals(recipientRef.getId())) {
            throw new BuckMeException(HttpStatus.BAD_REQUEST, "SELF_TRANSFER", "You can't BuckPix yourself. Use 'Buck Yourself' to stash money in Family Savings!");
        }

        // Deterministic lock order prevents deadlocks on concurrent bidirectional transfers
        Account sender;
        Account recipient;
        if (senderRef.getId().compareTo(recipientRef.getId()) < 0) {
            sender = lockAccount(senderRef.getId());
            recipient = lockAccount(recipientRef.getId());
        } else {
            recipient = lockAccount(recipientRef.getId());
            sender = lockAccount(senderRef.getId());
        }

        if (sender.getCheckingBalance().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS", "Insufficient Checking balance. Hit an ATM or hustle harder.");
        }

        BigDecimal recipientNewBalance = recipient.getCheckingBalance().add(amount);
        if (recipientNewBalance.compareTo(recipient.getTier().getCheckingLimit()) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "RECIPIENT_LIMIT_EXCEEDED",
                    "@" + recipient.getUser().getBuckTag() + "'s Checking account hit its tier cap ($" + recipient.getTier().getCheckingLimit() + ")."
            );
        }

        BigDecimal senderNewBalance = sender.getCheckingBalance().subtract(amount);
        sender.setCheckingBalance(senderNewBalance);
        recipient.setCheckingBalance(recipientNewBalance);

        Instant now = Instant.now();
        String memo = (request.description() == null || request.description().isBlank())
                ? "BuckPix transfer"
                : request.description().trim();

        Transaction debitTx = new Transaction(
                UUID.randomUUID(),
                cleanKey,
                sender,
                recipient,
                recipient.getUser().getBuckTag(),
                recipient.getUser().getFullName(),
                TransactionType.BUCKPIX_SENT,
                TransactionDirection.DEBIT,
                amount,
                senderNewBalance,
                memo,
                now
        );
        Transaction creditTx = new Transaction(
                UUID.randomUUID(),
                null,
                recipient,
                sender,
                sender.getUser().getBuckTag(),
                sender.getUser().getFullName(),
                TransactionType.BUCKPIX_RECEIVED,
                TransactionDirection.CREDIT,
                amount,
                recipientNewBalance,
                memo,
                now
        );

        transactionRepository.save(debitTx);
        transactionRepository.save(creditTx);

        return new TransactionDtos.OperationResultResponse(
                toItem(debitTx),
                AccountService.toSummary(sender),
                false,
                "transfer"
        );
    }

    @Transactional
    public TransactionDtos.OperationResultResponse buckYourself(
            UUID userId,
            TransactionDtos.AmountRequest request,
            String idempotencyKey
    ) {
        BigDecimal amount = normalizeAmount(request.amount());
        String cleanKey = normalizeIdempotencyKey(idempotencyKey, userId);

        if (cleanKey != null) {
            Optional<Transaction> existing = transactionRepository.findByIdempotencyKey(cleanKey);
            if (existing.isPresent()) {
                Account acc = accountRepository.findByUserIdWithUser(userId)
                        .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
                return new TransactionDtos.OperationResultResponse(toItem(existing.get()), AccountService.toSummary(acc), false, "buck_yourself");
            }
        }

        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        if (account.getCheckingBalance().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS", "Not enough funds in Checking to Buck Yourself.");
        }

        BigDecimal newChecking = account.getCheckingBalance().subtract(amount);
        BigDecimal newSavings = account.getSavingsBalance().add(amount);
        account.setCheckingBalance(newChecking);
        boolean tierUpgraded = account.updateSavingsAndRecalculateTier(newSavings);

        String memo = (request.description() == null || request.description().isBlank())
                ? "Buck Yourself · Family Savings deposit"
                : request.description().trim();

        Transaction tx = new Transaction(
                UUID.randomUUID(),
                cleanKey,
                account,
                account,
                "family.savings",
                "Family Savings Vault",
                TransactionType.BUCK_YOURSELF,
                TransactionDirection.INTERNAL,
                amount,
                newChecking,
                memo,
                Instant.now()
        );
        transactionRepository.save(tx);

        return new TransactionDtos.OperationResultResponse(
                toItem(tx),
                AccountService.toSummary(account),
                tierUpgraded,
                tierUpgraded ? "tier_up" : "buck_yourself"
        );
    }

    @Transactional
    public TransactionDtos.OperationResultResponse withdrawFromSavings(
            UUID userId,
            TransactionDtos.AmountRequest request,
            String idempotencyKey
    ) {
        BigDecimal amount = normalizeAmount(request.amount());
        String cleanKey = normalizeIdempotencyKey(idempotencyKey, userId);

        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        if (account.isSavingsLocked()) {
            throw new BuckMeException(
                    HttpStatus.LOCKED,
                    "SAVINGS_LOCKED",
                    "Family Savings Vault is locked! Unlock it in Family Savings settings if you really need emergency cash."
            );
        }

        if (account.getSavingsBalance().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_SAVINGS", "Not enough funds in Family Savings.");
        }

        BigDecimal newChecking = account.getCheckingBalance().add(amount);
        if (newChecking.compareTo(account.getTier().getCheckingLimit()) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CHECKING_LIMIT_EXCEEDED",
                    "Withdrawing that much exceeds your Checking cap ($" + account.getTier().getCheckingLimit() + ")."
            );
        }

        account.setCheckingBalance(newChecking);
        account.updateSavingsAndRecalculateTier(account.getSavingsBalance().subtract(amount));

        Transaction tx = new Transaction(
                UUID.randomUUID(),
                cleanKey,
                account,
                account,
                "family.savings",
                "Family Savings Vault",
                TransactionType.SAVINGS_WITHDRAW,
                TransactionDirection.CREDIT,
                amount,
                newChecking,
                "Emergency withdrawal from Family Savings",
                Instant.now()
        );
        transactionRepository.save(tx);

        return new TransactionDtos.OperationResultResponse(
                toItem(tx),
                AccountService.toSummary(account),
                false,
                "deposit"
        );
    }

    @Transactional
    public TransactionDtos.OperationResultResponse atmDeposit(
            UUID userId,
            TransactionDtos.AmountRequest request,
            String idempotencyKey
    ) {
        BigDecimal amount = normalizeAmount(request.amount());
        String cleanKey = normalizeIdempotencyKey(idempotencyKey, userId);

        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        if (account.getPocketCash().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_POCKET_CASH", "You don't have that much physical cash in your pocket.");
        }

        BigDecimal newChecking = account.getCheckingBalance().add(amount);
        if (newChecking.compareTo(account.getTier().getCheckingLimit()) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CHECKING_LIMIT_EXCEEDED",
                    "Checking account limit reached ($" + account.getTier().getCheckingLimit() + "). Buck Yourself into Family Savings to upgrade your tier!"
            );
        }

        account.setPocketCash(account.getPocketCash().subtract(amount));
        account.setCheckingBalance(newChecking);

        Transaction tx = new Transaction(
                UUID.randomUUID(),
                cleanKey,
                account,
                null,
                "leonida.atm",
                "Leonida ATM #407",
                TransactionType.ATM_DEPOSIT,
                TransactionDirection.CREDIT,
                amount,
                newChecking,
                "Cash deposited from pocket via ATM",
                Instant.now()
        );
        transactionRepository.save(tx);

        return new TransactionDtos.OperationResultResponse(
                toItem(tx),
                AccountService.toSummary(account),
                false,
                "deposit"
        );
    }

    @Transactional
    public TransactionDtos.OperationResultResponse atmWithdraw(
            UUID userId,
            TransactionDtos.AmountRequest request,
            String idempotencyKey
    ) {
        BigDecimal amount = normalizeAmount(request.amount());
        String cleanKey = normalizeIdempotencyKey(idempotencyKey, userId);

        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        if (account.getCheckingBalance().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS", "Insufficient Checking balance for ATM withdrawal.");
        }

        BigDecimal newPocket = account.getPocketCash().add(amount);
        if (newPocket.compareTo(Account.POCKET_CASH_LIMIT) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "POCKET_LIMIT_EXCEEDED",
                    "Pocket cash cap is $20,000.00 — walking around Leonida with more is asking to get busted."
            );
        }

        BigDecimal newChecking = account.getCheckingBalance().subtract(amount);
        account.setCheckingBalance(newChecking);
        account.setPocketCash(newPocket);

        Transaction tx = new Transaction(
                UUID.randomUUID(),
                cleanKey,
                account,
                null,
                "leonida.atm",
                "Leonida ATM #407",
                TransactionType.ATM_WITHDRAW,
                TransactionDirection.DEBIT,
                amount,
                newChecking,
                "Cash withdrawn to pocket via ATM",
                Instant.now()
        );
        transactionRepository.save(tx);

        return new TransactionDtos.OperationResultResponse(
                toItem(tx),
                AccountService.toSummary(account),
                false,
                "transfer"
        );
    }

    @Transactional
    public AccountDtos.AccountSummaryResponse claimStreetPayout(UUID userId, BigDecimal rawAmount) {
        BigDecimal amount = normalizeAmount(rawAmount);
        if (amount.compareTo(new BigDecimal("15000.00")) > 0) {
            throw new BuckMeException(HttpStatus.BAD_REQUEST, "PAYOUT_TOO_HIGH", "Single street payout is capped at $15,000.00.");
        }
        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        BigDecimal newPocket = account.getPocketCash().add(amount);
        if (newPocket.compareTo(Account.POCKET_CASH_LIMIT) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "POCKET_LIMIT_EXCEEDED",
                    "Your pockets are full ($20,000.00 max). Deposit cash at an ATM first!"
            );
        }
        account.setPocketCash(newPocket);
        return AccountService.toSummary(account);
    }

    @Transactional(readOnly = true)
    public TransactionDtos.StatementResponse getStatement(UUID userId, String filter, int page, int size) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        String normalizedFilter = filter == null ? "ALL" : filter.trim().toUpperCase(Locale.ROOT);
        Page<Transaction> txPage = switch (normalizedFilter) {
            case "IN" -> transactionRepository.findByAccountIdAndTypeInOrderByCreatedAtDesc(
                    account.getId(),
                    List.of(TransactionType.BUCKPIX_RECEIVED, TransactionType.ATM_DEPOSIT, TransactionType.SAVINGS_WITHDRAW, TransactionType.WELCOME_BONUS),
                    pageable
            );
            case "OUT" -> transactionRepository.findByAccountIdAndTypeInOrderByCreatedAtDesc(
                    account.getId(),
                    List.of(TransactionType.BUCKPIX_SENT, TransactionType.ATM_WITHDRAW),
                    pageable
            );
            case "SAVINGS" -> transactionRepository.findByAccountIdAndTypeInOrderByCreatedAtDesc(
                    account.getId(),
                    List.of(TransactionType.BUCK_YOURSELF, TransactionType.SAVINGS_WITHDRAW),
                    pageable
            );
            case "ATM" -> transactionRepository.findByAccountIdAndTypeInOrderByCreatedAtDesc(
                    account.getId(),
                    List.of(TransactionType.ATM_DEPOSIT, TransactionType.ATM_WITHDRAW),
                    pageable
            );
            default -> transactionRepository.findByAccountIdOrderByCreatedAtDesc(account.getId(), pageable);
        };

        return new TransactionDtos.StatementResponse(
                txPage.getContent().stream().map(BankingService::toItem).toList(),
                txPage.getNumber(),
                txPage.getSize(),
                txPage.getTotalElements(),
                txPage.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public List<TransactionDtos.PendingTransactionResponse> getPendingTransactions(UUID userId) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        return pendingRepository
                .findByAccountIdAndStatusOrderByCreatedAtDesc(account.getId(), PendingTransaction.Status.PENDING)
                .stream()
                .map(BankingService::toPendingResponse)
                .toList();
    }

    @Transactional
    public TransactionDtos.OperationResultResponse claimPendingTransaction(UUID userId, UUID pendingId) {
        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        PendingTransaction pending = pendingRepository.findByIdAndAccountId(pendingId, account.getId())
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "PENDING_NOT_FOUND", "Pending transaction not found."));

        if (pending.getStatus() != PendingTransaction.Status.PENDING) {
            throw new BuckMeException(HttpStatus.CONFLICT, "ALREADY_RESOLVED", "This pending transaction was already processed.");
        }

        BigDecimal newChecking = account.getCheckingBalance().add(pending.getAmount());
        if (newChecking.compareTo(account.getTier().getCheckingLimit()) > 0) {
            throw new BuckMeException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "CHECKING_LIMIT_EXCEEDED",
                    "Claiming $" + pending.getAmount() + " exceeds your Checking cap ($" + account.getTier().getCheckingLimit() + "). Buck Yourself into Family Savings to upgrade your tier!"
            );
        }

        account.setCheckingBalance(newChecking);
        pending.markClaimed();

        Transaction tx = new Transaction(
                UUID.randomUUID(),
                "pending-claim-" + pending.getId(),
                account,
                null,
                pending.getSenderTag(),
                pending.getSenderName(),
                TransactionType.BUCKPIX_RECEIVED,
                TransactionDirection.CREDIT,
                pending.getAmount(),
                newChecking,
                pending.getDescription() != null ? pending.getDescription() : "Claimed pending BuckMe payout",
                Instant.now()
        );
        transactionRepository.save(tx);

        return new TransactionDtos.OperationResultResponse(
                toItem(tx),
                AccountService.toSummary(account),
                false,
                "deposit"
        );
    }

    @Transactional
    public void declinePendingTransaction(UUID userId, UUID pendingId) {
        Account account = accountRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        PendingTransaction pending = pendingRepository.findByIdAndAccountId(pendingId, account.getId())
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "PENDING_NOT_FOUND", "Pending transaction not found."));
        if (pending.getStatus() == PendingTransaction.Status.PENDING) {
            pending.markDeclined();
        }
    }

    public static TransactionDtos.PendingTransactionResponse toPendingResponse(PendingTransaction p) {
        return new TransactionDtos.PendingTransactionResponse(
                p.getId(),
                p.getSenderName(),
                p.getSenderTag(),
                p.getSenderAvatarColor(),
                p.getAmount(),
                p.getDescription(),
                p.getStatus().name(),
                p.getCreatedAt()
        );
    }

    private Account lockAccount(UUID accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
    }

    private static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BuckMeException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Amount must be greater than $0.00.");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static String normalizeIdempotencyKey(String key, UUID userId) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        return userId + ":" + trimmed.substring(0, Math.min(trimmed.length(), 80));
    }

    public static TransactionDtos.TransactionItemResponse toItem(Transaction tx) {
        return new TransactionDtos.TransactionItemResponse(
                tx.getId(),
                tx.getType().name(),
                tx.getDirection().name(),
                tx.getAmount(),
                tx.getBalanceAfter(),
                tx.getCounterpartyTag(),
                tx.getCounterpartyName(),
                tx.getDescription(),
                tx.getCreatedAt()
        );
    }
}
