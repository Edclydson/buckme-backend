package com.buckme.transaction;

import com.buckme.account.AccountDtos;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    public record TransferRequest(
            @NotBlank @Size(max = 160) String recipient,
            @NotNull @DecimalMin("0.01") @DecimalMax("2000000.00") BigDecimal amount,
            @Size(max = 200) String description
    ) {}

    public record AmountRequest(
            @NotNull @DecimalMin("0.01") @DecimalMax("2000000.00") BigDecimal amount,
            @Size(max = 200) String description
    ) {}

    public record TransactionItemResponse(
            UUID id,
            String type,
            String direction,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String counterpartyTag,
            String counterpartyName,
            String description,
            Instant createdAt
    ) {}

    public record OperationResultResponse(
            TransactionItemResponse transaction,
            AccountDtos.AccountSummaryResponse account,
            boolean tierUpgraded,
            String sfxCue,
            boolean pending
    ) {
        public OperationResultResponse(
                TransactionItemResponse transaction,
                AccountDtos.AccountSummaryResponse account,
                boolean tierUpgraded,
                String sfxCue
        ) {
            this(transaction, account, tierUpgraded, sfxCue, false);
        }
    }

    public record StatementResponse(
            List<TransactionItemResponse> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record SentPendingResponse(
            UUID id,
            String recipientName,
            String recipientTag,
            String recipientAvatarColor,
            BigDecimal amount,
            String description,
            String status,
            Instant createdAt
    ) {}

    public record PendingTransactionResponse(
            UUID id,
            String kind,
            String senderName,
            String senderTag,
            String senderAvatarColor,
            BigDecimal amount,
            String description,
            String status,
            Instant createdAt
    ) {}
}
