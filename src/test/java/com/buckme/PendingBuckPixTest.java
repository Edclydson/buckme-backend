package com.buckme;

import com.buckme.account.AccountDtos.AccountSummaryResponse;
import com.buckme.account.AccountService;
import com.buckme.auth.AuthDtos;
import com.buckme.auth.AuthService;
import com.buckme.common.BuckMeException;
import com.buckme.transaction.BankingService;
import com.buckme.transaction.TransactionDtos.AmountRequest;
import com.buckme.transaction.TransactionDtos.OperationResultResponse;
import com.buckme.transaction.TransactionDtos.PendingTransactionResponse;
import com.buckme.transaction.TransactionDtos.TransactionItemResponse;
import com.buckme.transaction.TransactionDtos.TransferRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class PendingBuckPixTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private BankingService bankingService;

    private AuthDtos.UserProfileResponse sender;
    private AuthDtos.UserProfileResponse recipient;

    @BeforeEach
    void recipientIsAtTheStarterCap() {
        sender = register("Jason Duval");
        recipient = register("Lucia Caminos");
        fill(recipient);
    }

    @Test
    void shouldHoldTheMoneyWhenTheRecipientIsAtTheCap() {
        OperationResultResponse result = pix("500.00", null);

        assertThat(result.pending()).isTrue();
        assertThat(result.transaction().type()).isEqualTo("BUCKPIX_SENT");
        assertThat(checking(sender)).isEqualByComparingTo("2000.00");
        assertThat(checking(recipient)).isEqualByComparingTo("15000.00");
        assertThat(types(recipient)).doesNotContain("BUCKPIX_RECEIVED");
        PendingTransactionResponse pending = onlyPending();
        assertThat(pending.amount()).isEqualByComparingTo("500.00");
        assertThat(pending.senderTag()).isEqualTo(sender.buckTag());
        assertThat(pending.description()).isEqualTo("Gig");
    }

    @Test
    void shouldCreditDirectlyUpToTheExactCap() {
        bankingService.atmWithdraw(recipient.id(), new AmountRequest(new BigDecimal("500.00"), null), null);

        assertThat(pix("500.00", null).pending()).isFalse();
        assertThat(checking(recipient)).isEqualByComparingTo("15000.00");
        assertThat(pix("0.01", null).pending()).isTrue();
    }

    @Test
    void shouldNotDebitTwiceWhenAPendingTransferIsReplayed() {
        OperationResultResponse first = pix("500.00", "k");
        OperationResultResponse replay = pix("500.00", "k");

        assertThat(replay.transaction().id()).isEqualTo(first.transaction().id());
        assertThat(replay.pending()).isTrue();
        assertThat(checking(sender)).isEqualByComparingTo("2000.00");
        onlyPending();
    }

    @Test
    void shouldStillRequireFundsFromTheSender() {
        assertThatThrownBy(() -> pix("2500.01", null)).isInstanceOf(BuckMeException.class).hasMessageContaining("Insufficient");
        assertThat(bankingService.getPendingTransactions(recipient.id())).isEmpty();
    }

    @Test
    void shouldBeClaimableAfterFreeingSpace() {
        pix("500.00", null);
        UUID id = onlyPending().id();
        assertThatThrownBy(() -> bankingService.claimPendingTransaction(recipient.id(), id))
                .isInstanceOf(BuckMeException.class).hasMessageContaining("cap");

        bankingService.atmWithdraw(recipient.id(), new AmountRequest(new BigDecimal("500.00"), null), null);
        bankingService.claimPendingTransaction(recipient.id(), id);

        assertThat(checking(recipient)).isEqualByComparingTo("15000.00");
        assertThat(checking(sender)).isEqualByComparingTo("2000.00");
        assertThat(bankingService.getPendingTransactions(recipient.id())).isEmpty();
    }

    @Test
    void shouldBeClaimableAfterATierUpgrade() {
        pix("500.00", null);
        assertThat(bankingService.buckYourself(recipient.id(), new AmountRequest(new BigDecimal("10000.00"), null), null)
                .tierUpgraded()).isTrue();

        bankingService.claimPendingTransaction(recipient.id(), onlyPending().id());

        assertThat(checking(recipient)).isEqualByComparingTo("5500.00");
    }

    @Test
    void shouldRefundTheSenderOnceWhenDeclined() {
        pix("500.00", null);
        UUID id = onlyPending().id();

        bankingService.declinePendingTransaction(recipient.id(), id);
        bankingService.declinePendingTransaction(recipient.id(), id);

        assertThat(checking(sender)).isEqualByComparingTo("2500.00");
        assertThat(types(sender)).containsOnlyOnce("BUCKPIX_REFUNDED");
        assertThatThrownBy(() -> bankingService.claimPendingTransaction(recipient.id(), id))
                .isInstanceOf(BuckMeException.class).hasMessageContaining("already processed");
    }

    @Test
    void shouldHoldTheRefundWhenTheSenderIsNowAtTheCap() {
        pix("500.00", null);
        fill(sender);

        bankingService.declinePendingTransaction(recipient.id(), onlyPending().id());

        assertRefundWaitsForSender();
    }

    @Test
    void shouldHoldTheRefundOfACancellationWhenTheSenderIsNowAtTheCap() {
        pix("500.00", null);
        fill(sender);

        bankingService.cancelPendingTransaction(sender.id(), onlySent());

        assertRefundWaitsForSender();
    }

    @Test
    void shouldRefundOnceWhenTheSenderCancels() {
        pix("500.00", null);
        UUID id = onlySent();

        bankingService.cancelPendingTransaction(sender.id(), id);
        bankingService.cancelPendingTransaction(sender.id(), id);
        bankingService.declinePendingTransaction(recipient.id(), id);

        assertThat(checking(sender)).isEqualByComparingTo("2500.00");
        assertThat(types(sender)).containsOnlyOnce("BUCKPIX_REFUNDED");
        assertThat(bankingService.getPendingTransactions(recipient.id())).isEmpty();
        assertThat(bankingService.getSentPendingTransactions(sender.id())).isEmpty();
        assertAlreadyProcessed(() -> bankingService.claimPendingTransaction(recipient.id(), id));
    }

    @Test
    void shouldNotCancelWhatWasAlreadyClaimedOrDeclined() {
        pix("500.00", null);
        UUID declined = onlySent();
        bankingService.declinePendingTransaction(recipient.id(), declined);
        assertAlreadyProcessed(() -> bankingService.cancelPendingTransaction(sender.id(), declined));

        pix("500.00", null);
        UUID claimed = onlySent();
        bankingService.atmWithdraw(recipient.id(), new AmountRequest(new BigDecimal("500.00"), null), null);
        bankingService.claimPendingTransaction(recipient.id(), claimed);
        assertAlreadyProcessed(() -> bankingService.cancelPendingTransaction(sender.id(), claimed));

        assertThat(checking(sender)).isEqualByComparingTo("2000.00");
    }

    @Test
    void shouldNotLetOthersResolveThePending() {
        pix("500.00", null);
        UUID id = onlyPending().id();

        assertThatThrownBy(() -> bankingService.declinePendingTransaction(sender.id(), id))
                .isInstanceOf(BuckMeException.class).hasMessageContaining("not found");
        assertThat(checking(sender)).isEqualByComparingTo("2000.00");
    }

    @Test
    void shouldConserveMoneyWhenClaimDeclineAndCancelRace() {
        bankingService.atmWithdraw(recipient.id(), new AmountRequest(new BigDecimal("100.00"), null), null);
        BigDecimal total = checking(sender).add(checking(recipient));

        for (int round = 0; round < 15; round++) {
            pix("101.00", null);
            UUID id = onlyPending().id();
            bankingService.atmWithdraw(recipient.id(), new AmountRequest(BigDecimal.ONE, null), null);
            total = total.subtract(BigDecimal.ONE);

            CompletableFuture<Boolean> claim = CompletableFuture.supplyAsync(() -> {
                try {
                    bankingService.claimPendingTransaction(recipient.id(), id);
                    return true;
                } catch (BuckMeException alreadyDeclined) {
                    return false;
                }
            });
            CompletableFuture<Void> decline = CompletableFuture.runAsync(
                    () -> bankingService.declinePendingTransaction(recipient.id(), id));
            CompletableFuture<Void> cancel = CompletableFuture.runAsync(() -> {
                try {
                    bankingService.cancelPendingTransaction(sender.id(), id);
                } catch (BuckMeException alreadyResolved) {
                    // another resolution won the race
                }
            });
            boolean claimed = claim.join();
            cancel.join();
            decline.join();

            assertThat(checking(sender).add(checking(recipient))).as("round " + round).isEqualByComparingTo(total);
            if (claimed) {
                bankingService.atmWithdraw(recipient.id(), new AmountRequest(new BigDecimal("101.00"), null), null);
                total = total.subtract(new BigDecimal("101.00"));
            }
            bankingService.atmDeposit(recipient.id(), new AmountRequest(BigDecimal.ONE, null), null);
            total = total.add(BigDecimal.ONE);
        }
    }

    private void assertRefundWaitsForSender() {
        assertThat(checking(sender)).isEqualByComparingTo("15000.00");
        assertThat(types(sender)).doesNotContain("BUCKPIX_REFUNDED");
        assertThat(bankingService.getSentPendingTransactions(sender.id())).isEmpty();
        List<PendingTransactionResponse> waiting = bankingService.getPendingTransactions(sender.id());
        assertThat(waiting).hasSize(1);
        assertThat(waiting.get(0).kind()).isEqualTo("REFUND");
        UUID refund = waiting.get(0).id();

        assertThatThrownBy(() -> bankingService.declinePendingTransaction(sender.id(), refund))
                .isInstanceOf(BuckMeException.class).hasMessageContaining("your own money");
        assertThatThrownBy(() -> bankingService.cancelPendingTransaction(sender.id(), refund))
                .isInstanceOf(BuckMeException.class).hasMessageContaining("not found");
        assertThatThrownBy(() -> bankingService.claimPendingTransaction(sender.id(), refund))
                .isInstanceOf(BuckMeException.class).hasMessageContaining("cap");

        bankingService.buckYourself(sender.id(), new AmountRequest(new BigDecimal("500.00"), null), null);
        bankingService.claimPendingTransaction(sender.id(), refund);

        assertThat(checking(sender)).isEqualByComparingTo("15000.00");
        assertThat(types(sender)).containsOnlyOnce("BUCKPIX_REFUNDED");
        assertAlreadyProcessed(() -> bankingService.claimPendingTransaction(sender.id(), refund));
    }

    private static void assertAlreadyProcessed(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(BuckMeException.class).hasMessageContaining("already processed");
    }

    private UUID onlySent() {
        var sent = bankingService.getSentPendingTransactions(sender.id());
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).recipientTag()).isEqualTo(recipient.buckTag());
        return sent.get(0).id();
    }

    private AuthDtos.UserProfileResponse register(String name) {
        String tag = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return authService.register(new AuthDtos.RegisterRequest(name, tag + "@buckme.vc", tag, "Secret123!")).user();
    }

    private void fill(AuthDtos.UserProfileResponse user) {
        AccountSummaryResponse account = accountService.getMyAccount(user.id());
        BigDecimal missing = account.checkingLimit().subtract(account.checkingBalance());
        bankingService.claimStreetPayout(user.id(), missing);
        bankingService.atmDeposit(user.id(), new AmountRequest(missing, null), null);
    }

    private OperationResultResponse pix(String amount, String key) {
        return bankingService.transferBuckPix(sender.id(), new TransferRequest(recipient.buckTag(), new BigDecimal(amount), "Gig"), key);
    }

    private BigDecimal checking(AuthDtos.UserProfileResponse user) {
        return accountService.getMyAccount(user.id()).checkingBalance();
    }

    private PendingTransactionResponse onlyPending() {
        List<PendingTransactionResponse> pending = bankingService.getPendingTransactions(recipient.id());
        assertThat(pending).hasSize(1);
        return pending.get(0);
    }

    private List<String> types(AuthDtos.UserProfileResponse user) {
        return bankingService.getStatement(user.id(), "ALL", 0, 50).items().stream().map(TransactionItemResponse::type).toList();
    }
}
