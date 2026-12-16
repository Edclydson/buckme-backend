package com.buckme;

import com.buckme.account.AccountDtos;
import com.buckme.account.AccountService;
import com.buckme.auth.AuthDtos;
import com.buckme.auth.AuthService;
import com.buckme.card.CardDtos;
import com.buckme.card.CardService;
import com.buckme.common.BuckMeException;
import com.buckme.transaction.BankingService;
import com.buckme.transaction.TransactionDtos;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class BankingIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private BankingService bankingService;

    @Autowired
    private CardService cardService;

    @Test
    void shouldExecuteFullBankingLifecycleWithIdempotencyAndTiers() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        AuthDtos.AuthResponse alice = authService.register(new AuthDtos.RegisterRequest(
                "Alice Vice",
                "alice." + suffix + "@buckme.vc",
                "alice." + suffix,
                "Secret123!"
        ));
        AuthDtos.AuthResponse bob = authService.register(new AuthDtos.RegisterRequest(
                "Bob Leonida",
                "bob." + suffix + "@buckme.vc",
                "bob." + suffix,
                "Secret123!"
        ));

        assertThat(alice.token()).isNotBlank();
        UUID aliceId = alice.user().id();
        UUID bobId = bob.user().id();

        // Initial balances: Checking $2,500, Pocket $1,500
        AccountDtos.AccountSummaryResponse aliceInitial = accountService.getMyAccount(aliceId);
        assertThat(aliceInitial.checkingBalance()).isEqualByComparingTo("2500.00");
        assertThat(aliceInitial.pocketCash()).isEqualByComparingTo("1500.00");
        assertThat(aliceInitial.tier()).isEqualTo("STARTER");

        // BuckPix P2P transfer with Idempotency-Key
        String idemKey = "tx-" + suffix;
        TransactionDtos.OperationResultResponse tx1 = bankingService.transferBuckPix(
                aliceId,
                new TransactionDtos.TransferRequest("@" + bob.user().buckTag(), new BigDecimal("500.00"), "Vice coffee"),
                idemKey
        );
        TransactionDtos.OperationResultResponse tx1Retry = bankingService.transferBuckPix(
                aliceId,
                new TransactionDtos.TransferRequest("@" + bob.user().buckTag(), new BigDecimal("500.00"), "Vice coffee"),
                idemKey
        );

        assertThat(tx1.transaction().id()).isEqualTo(tx1Retry.transaction().id());
        assertThat(accountService.getMyAccount(aliceId).checkingBalance()).isEqualByComparingTo("2000.00");
        assertThat(accountService.getMyAccount(bobId).checkingBalance()).isEqualByComparingTo("3000.00");

        // Street payout + ATM deposit + Buck Yourself -> upgrade from STARTER to HUSTLER ($10,000 savings)
        bankingService.claimStreetPayout(aliceId, new BigDecimal("10000.00"));
        bankingService.atmDeposit(aliceId, new TransactionDtos.AmountRequest(new BigDecimal("10000.00"), null), null);

        TransactionDtos.OperationResultResponse tierUp = bankingService.buckYourself(
                aliceId,
                new TransactionDtos.AmountRequest(new BigDecimal("10000.00"), "Road to Hustler"),
                null
        );
        assertThat(tierUp.tierUpgraded()).isTrue();
        assertThat(tierUp.sfxCue()).isEqualTo("tier_up");
        assertThat(tierUp.account().tier()).isEqualTo("HUSTLER");
        assertThat(tierUp.account().checkingLimit()).isEqualByComparingTo("100000.00");

        // Savings Vault lock enforcement
        assertThatThrownBy(() -> bankingService.withdrawFromSavings(
                aliceId,
                new TransactionDtos.AmountRequest(new BigDecimal("100.00"), null),
                null
        )).isInstanceOf(BuckMeException.class)
                .hasMessageContaining("locked");

        // Unlock and withdraw
        accountService.updateSavingsLock(aliceId, false);
        TransactionDtos.OperationResultResponse withdraw = bankingService.withdrawFromSavings(
                aliceId,
                new TransactionDtos.AmountRequest(new BigDecimal("250.00"), null),
                null
        );
        assertThat(withdraw.account().savingsBalance()).isEqualByComparingTo("9750.00");

        // Virtual Card freeze & limit update
        CardDtos.VirtualCardResponse frozenCard = cardService.setFrozen(aliceId, true);
        assertThat(frozenCard.frozen()).isTrue();
        CardDtos.VirtualCardResponse updatedCard = cardService.updateLimit(aliceId, new BigDecimal("25000.00"));
        assertThat(updatedCard.spendingLimit()).isEqualByComparingTo("25000.00");

        // Statement contains recorded ledger entries
        TransactionDtos.StatementResponse statement = bankingService.getStatement(aliceId, "ALL", 0, 20);
        assertThat(statement.items()).hasSizeGreaterThanOrEqualTo(5);
    }

    @Test
    void shouldEnforcePocketCashLimit() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        AuthDtos.AuthResponse user = authService.register(new AuthDtos.RegisterRequest(
                "Pocket Tester",
                "pocket." + suffix + "@buckme.vc",
                "pocket." + suffix,
                "Secret123!"
        ));
        UUID userId = user.user().id();

        bankingService.claimStreetPayout(userId, new BigDecimal("15000.00")); // now $16,500
        assertThatThrownBy(() -> bankingService.claimStreetPayout(userId, new BigDecimal("5000.00")))
                .isInstanceOf(BuckMeException.class)
                .hasMessageContaining("20,000");
    }
}
