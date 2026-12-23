package com.buckme.transaction;

import com.buckme.account.AccountDtos;
import com.buckme.auth.BuckMePrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final BankingService bankingService;

    public TransactionController(BankingService bankingService) {
        this.bankingService = bankingService;
    }

    @GetMapping("/pending")
    public List<TransactionDtos.PendingTransactionResponse> getPending(
            @AuthenticationPrincipal BuckMePrincipal principal
    ) {
        return bankingService.getPendingTransactions(principal.userId());
    }

    @GetMapping("/pending/sent")
    public List<TransactionDtos.SentPendingResponse> getSentPending(
            @AuthenticationPrincipal BuckMePrincipal principal
    ) {
        return bankingService.getSentPendingTransactions(principal.userId());
    }

    @PostMapping("/pending/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelPending(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @PathVariable UUID id
    ) {
        bankingService.cancelPendingTransaction(principal.userId(), id);
    }

    @PostMapping("/pending/{id}/claim")
    public TransactionDtos.OperationResultResponse claimPending(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @PathVariable UUID id
    ) {
        return bankingService.claimPendingTransaction(principal.userId(), id);
    }

    @PostMapping("/pending/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void declinePending(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @PathVariable UUID id
    ) {
        bankingService.declinePendingTransaction(principal.userId(), id);
    }

    @GetMapping
    public TransactionDtos.StatementResponse getStatement(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @RequestParam(defaultValue = "ALL") String filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return bankingService.getStatement(principal.userId(), filter, page, size);
    }

    @PostMapping("/buckpix")
    public TransactionDtos.OperationResultResponse transferBuckPix(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody TransactionDtos.TransferRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return bankingService.transferBuckPix(principal.userId(), request, idempotencyKey);
    }

    @PostMapping("/buck-yourself")
    public TransactionDtos.OperationResultResponse buckYourself(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody TransactionDtos.AmountRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return bankingService.buckYourself(principal.userId(), request, idempotencyKey);
    }

    @PostMapping("/savings/withdraw")
    public TransactionDtos.OperationResultResponse withdrawSavings(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody TransactionDtos.AmountRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return bankingService.withdrawFromSavings(principal.userId(), request, idempotencyKey);
    }

    @PostMapping("/atm/deposit")
    public TransactionDtos.OperationResultResponse atmDeposit(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody TransactionDtos.AmountRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return bankingService.atmDeposit(principal.userId(), request, idempotencyKey);
    }

    @PostMapping("/atm/withdraw")
    public TransactionDtos.OperationResultResponse atmWithdraw(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody TransactionDtos.AmountRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return bankingService.atmWithdraw(principal.userId(), request, idempotencyKey);
    }

    @PostMapping("/atm/payout")
    public AccountDtos.AccountSummaryResponse claimStreetPayout(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody TransactionDtos.AmountRequest request
    ) {
        return bankingService.claimStreetPayout(principal.userId(), request.amount());
    }
}
