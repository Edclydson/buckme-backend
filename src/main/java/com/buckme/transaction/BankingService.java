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
import java.util.Objects;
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

        UUID senderId = accountRepository.findIdByUserId(senderUserId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        String recipientInput = request.recipient().trim();
        String cleanedTag = AuthService.sanitizeTag(recipientInput);
        UUID recipientId = accountRepository.findIdByUserBuckTagOrEmail(cleanedTag)
                .or(() -> accountRepository.findIdByUserBuckTagOrEmail(recipientInput))
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "RECIPIENT_NOT_FOUND", "No BuckMe user found for '" + recipientInput + "'."));

        if (senderId.equals(recipientId)) {
            throw new BuckMeException(HttpStatus.BAD_REQUEST, "SELF_TRANSFER", "You can't BuckPix yourself. Use 'Buck Yourself' to stash money in Family Savings!");
        }

        lockInOrder(senderId, recipientId);
        Account sender = lockAccount(senderId);
        Account recipient = lockAccount(recipientId);

        Optional<Transaction> replayed = findReplay(cleanKey, TransactionType.BUCKPIX_SENT, amount, recipientId);
        if (replayed.isPresent()) {
            boolean wasPending = pendingRepository.existsByOriginTransactionId(replayed.get().getId());
            return new TransactionDtos.OperationResultResponse(toItem(replayed.get()), AccountService.toSummary(sender), false, "transfer", wasPending);
        }

        if (sender.getCheckingBalance().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS", "Insufficient Checking balance. Hit an ATM or hustle harder.");
        }

        BigDecimal recipientNewBalance = recipient.getCheckingBalance().add(amount);
        boolean pending = recipientNewBalance.compareTo(recipient.getTier().getCheckingLimit()) > 0;

        BigDecimal senderNewBalance = sender.getCheckingBalance().subtract(amount);
        sender.setCheckingBalance(senderNewBalance);

        Instant now = Instant.now();
        String memo = memoOrDefault(request.description(), "BuckPix transfer");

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
        debitTx = transactionRepository.save(debitTx);

        if (pending) {
            // The money has left the sender and waits here until the recipient claims or declines it
            pendingRepository.save(new PendingTransaction(
                    UUID.randomUUID(),
                    recipient,
                    debitTx,
                    PendingTransaction.Kind.TRANSFER,
                    sender.getUser().getFullName(),
                    sender.getUser().getBuckTag(),
                    sender.getUser().getAvatarColor(),
                    amount,
                    memo,
                    now
            ));
        } else {
            recipient.setCheckingBalance(recipientNewBalance);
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
            transactionRepository.save(creditTx);
        }

        return new TransactionDtos.OperationResultResponse(
                toItem(debitTx),
                AccountService.toSummary(sender),
                false,
                "transfer",
                pending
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

        Account account = accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));

        Optional<Transaction> replayed = findReplay(cleanKey, TransactionType.BUCK_YOURSELF, amount, account.getId());
        if (replayed.isPresent()) {
            return new TransactionDtos.OperationResultResponse(toItem(replayed.get()), AccountService.toSummary(account), false, "buck_yourself");
        }

        if (account.getCheckingBalance().compareTo(amount) < 0) {
            throw new BuckMeException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS", "Not enough funds in Checking to Buck Yourself.");
        }

        BigDecimal newChecking = account.getCheckingBalance().subtract(amount);
        BigDecimal newSavings = account.getSavingsBalance().add(amount);
        account.setCheckingBalance(newChecking);
        boolean tierUpgraded = account.updateSavingsAndRecalculateTier(newSavings);

        String memo = memoOrDefault(request.description(), "Buck Yourself · Family Savings deposit");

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

        Optional<Transaction> replayed = findReplay(cleanKey, TransactionType.SAVINGS_WITHDRAW, amount, account.getId());
        if (replayed.isPresent()) {
            return new TransactionDtos.OperationResultResponse(toItem(replayed.get()), AccountService.toSummary(account), false, "deposit");
        }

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
                memoOrDefault(request.description(), "Emergency withdrawal from Family Savings"),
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

        Optional<Transaction> replayed = findReplay(cleanKey, TransactionType.ATM_DEPOSIT, amount, null);
        if (replayed.isPresent()) {
            return new TransactionDtos.OperationResultResponse(toItem(replayed.get()), AccountService.toSummary(account), false, "deposit");
        }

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
                memoOrDefault(request.description(), "Cash deposited from pocket via ATM"),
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

        Optional<Transaction> replayed = findReplay(cleanKey, TransactionType.ATM_WITHDRAW, amount, null);
        if (replayed.isPresent()) {
            return new TransactionDtos.OperationResultResponse(toItem(replayed.get()), AccountService.toSummary(account), false, "transfer");
        }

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
                memoOrDefault(request.description(), "Cash withdrawn to pocket via ATM"),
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
                    List.of(TransactionType.BUCKPIX_RECEIVED, TransactionType.BUCKPIX_REFUNDED, TransactionType.ATM_DEPOSIT, TransactionType.SAVINGS_WITHDRAW, TransactionType.WELCOME_BONUS),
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
        boolean refund = pending.getKind() == PendingTransaction.Kind.REFUND;

        Transaction tx = new Transaction(
                UUID.randomUUID(),
                "pending-claim-" + pending.getId(),
                account,
                counterpartyOf(pending),
                pending.getSenderTag(),
                pending.getSenderName(),
                refund ? TransactionType.BUCKPIX_REFUNDED : TransactionType.BUCKPIX_RECEIVED,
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

    @Transactional(readOnly = true)
    public List<TransactionDtos.SentPendingResponse> getSentPendingTransactions(UUID userId) {
        UUID senderId = accountRepository.findIdByUserId(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        return pendingRepository.findOpenSentBy(senderId).stream()
                .map(p -> new TransactionDtos.SentPendingResponse(
                        p.getId(),
                        p.getAccount().getUser().getFullName(),
                        p.getAccount().getUser().getBuckTag(),
                        p.getAccount().getUser().getAvatarColor(),
                        p.getAmount(),
                        p.getDescription(),
                        p.getStatus().name(),
                        p.getCreatedAt()
                ))
                .toList();
    }

    @Transactional
    public void declinePendingTransaction(UUID userId, UUID pendingId) {
        UUID recipientId = accountRepository.findIdByUserId(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        // Empty for pendings that predate the origin link: nobody was debited, so there is nothing to refund
        Optional<UUID> senderId = pendingRepository.findSenderAccountId(pendingId, recipientId);
        if (senderId.isPresent()) {
            lockInOrder(senderId.get(), recipientId);
        } else {
            lockAccount(recipientId);
        }

        PendingTransaction pending = pendingRepository.findByIdAndAccountId(pendingId, recipientId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "PENDING_NOT_FOUND", "Pending transaction not found."));
        if (pending.getKind() == PendingTransaction.Kind.REFUND) {
            throw new BuckMeException(HttpStatus.CONFLICT, "REFUND_NOT_DECLINABLE", "This is your own money coming back. Free up space in Checking and claim it.");
        }
        if (pending.getStatus() != PendingTransaction.Status.PENDING) {
            return;
        }
        pending.markDeclined();
        if (senderId.isPresent()) {
            Account recipient = lockAccount(recipientId);
            refund(pending, lockAccount(senderId.get()), recipient, "BuckPix declined by @" + recipient.getUser().getBuckTag());
        }
    }

    @Transactional
    public void cancelPendingTransaction(UUID userId, UUID pendingId) {
        UUID senderId = accountRepository.findIdByUserId(userId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        UUID recipientId = pendingRepository.findRecipientAccountId(pendingId, senderId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "PENDING_NOT_FOUND", "Pending transaction not found."));
        lockInOrder(senderId, recipientId);

        PendingTransaction pending = pendingRepository.findByIdAndAccountId(pendingId, recipientId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "PENDING_NOT_FOUND", "Pending transaction not found."));
        if (pending.getStatus() == PendingTransaction.Status.CANCELLED) {
            return;
        }
        if (pending.getStatus() != PendingTransaction.Status.PENDING) {
            throw new BuckMeException(HttpStatus.CONFLICT, "ALREADY_RESOLVED", "This pending transaction was already processed.");
        }
        pending.markCancelled();
        Account recipient = lockAccount(recipientId);
        refund(pending, lockAccount(senderId), recipient, "Cancelled BuckPix to @" + recipient.getUser().getBuckTag());
    }

    /** Returns the money to the sender, or leaves it pending for them when it would exceed their Checking cap. */
    private void refund(PendingTransaction pending, Account sender, Account recipient, String memo) {
        Instant now = Instant.now();
        BigDecimal senderNewBalance = sender.getCheckingBalance().add(pending.getAmount());
        if (senderNewBalance.compareTo(sender.getTier().getCheckingLimit()) > 0) {
            pendingRepository.save(new PendingTransaction(
                    UUID.randomUUID(),
                    sender,
                    pending.getOriginTransaction(),
                    PendingTransaction.Kind.REFUND,
                    recipient.getUser().getFullName(),
                    recipient.getUser().getBuckTag(),
                    recipient.getUser().getAvatarColor(),
                    pending.getAmount(),
                    memo,
                    now
            ));
            return;
        }
        sender.setCheckingBalance(senderNewBalance);
        transactionRepository.save(new Transaction(
                UUID.randomUUID(),
                "pending-refund-" + pending.getId(),
                sender,
                recipient,
                recipient.getUser().getBuckTag(),
                recipient.getUser().getFullName(),
                TransactionType.BUCKPIX_REFUNDED,
                TransactionDirection.CREDIT,
                pending.getAmount(),
                senderNewBalance,
                memo,
                now
        ));
    }

    private static Account counterpartyOf(PendingTransaction pending) {
        Transaction origin = pending.getOriginTransaction();
        if (origin == null) {
            return null;
        }
        return pending.getKind() == PendingTransaction.Kind.REFUND ? origin.getCounterpartyAccount() : origin.getAccount();
    }

    public static TransactionDtos.PendingTransactionResponse toPendingResponse(PendingTransaction p) {
        return new TransactionDtos.PendingTransactionResponse(
                p.getId(),
                p.getKind().name(),
                p.getSenderName(),
                p.getSenderTag(),
                p.getSenderAvatarColor(),
                p.getAmount(),
                p.getDescription(),
                p.getStatus().name(),
                p.getCreatedAt()
        );
    }

    /** Deterministic lock order prevents deadlocks on concurrent operations over the same two accounts. */
    private void lockInOrder(UUID a, UUID b) {
        boolean aFirst = a.compareTo(b) < 0;
        lockAccount(aFirst ? a : b);
        lockAccount(aFirst ? b : a);
    }

    private Account lockAccount(UUID accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new BuckMeException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
    }

    /** Call only while holding the lock on the user's account, so simultaneous requests with one key are serialized. */
    private Optional<Transaction> findReplay(String key, TransactionType type, BigDecimal amount, UUID counterpartyId) {
        if (key == null) {
            return Optional.empty();
        }
        Optional<Transaction> existing = transactionRepository.findByIdempotencyKey(key);
        existing.ifPresent(tx -> {
            UUID existingCounterparty = tx.getCounterpartyAccount() == null ? null : tx.getCounterpartyAccount().getId();
            if (tx.getType() != type
                    || tx.getAmount().compareTo(amount) != 0
                    || !Objects.equals(existingCounterparty, counterpartyId)) {
                throw new BuckMeException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED", "This Idempotency-Key was already used for a different operation.");
            }
        });
        return existing;
    }

    private static String memoOrDefault(String description, String fallback) {
        return description == null || description.isBlank() ? fallback : description.trim();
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
