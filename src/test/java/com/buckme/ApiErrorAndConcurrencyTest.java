package com.buckme;

import com.buckme.account.Account;
import com.buckme.account.AccountRepository;
import com.buckme.transaction.PendingTransaction;
import com.buckme.transaction.PendingTransactionRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

/** Exercises the real HTTP stack: error dispatches and row locks are invisible to MockMvc and service tests. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApiErrorAndConcurrencyTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PendingTransactionRepository pendingRepository;

    private record Session(UUID userId, String tag, String token) {}

    @Test
    void shouldReportClientErrorsWithTheirOwnStatus() {
        Session s = register("Jason Duval");

        assertProblem(send("POST", "/transactions/buckpix", "{oops", s, null), 400, "BAD_REQUEST");
        assertProblem(send("POST", "/transactions/pending/abc/claim", null, s, null), 400, "BAD_REQUEST");
        assertProblem(send("GET", "/account/lookup", null, s, null), 400, "BAD_REQUEST");
        assertProblem(send("GET", "/missing", null, s, null), 404, "NOT_FOUND");
        assertProblem(send("DELETE", "/card", null, s, null), 405, "METHOD_NOT_ALLOWED");
        assertProblem(send("POST", "/transactions/buckpix", "{\"recipient\":\"\",\"amount\":0}", s, null), 400, "VALIDATION_ERROR");
        assertProblem(send("POST", "/auth/login", "{oops", null, null), 400, "BAD_REQUEST");
    }

    @Test
    void shouldStillRejectMissingOrInvalidTokens() {
        Session forged = new Session(UUID.randomUUID(), "x", "not-a-token");

        assertThat(send("GET", "/account/me", null, null, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/account/me", null, forged, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/missing", null, null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void shouldRegisterTheLongestAcceptedName() {
        Session s = register("N".repeat(120));

        String card = send("GET", "/card", null, s, null).body();
        assertThat(JsonPath.<String>read(card, "$.holderName")).hasSize(120);
    }

    @Test
    void shouldReplaySingleAccountOperations() {
        Session s = register("Jason Duval");
        send("PATCH", "/account/savings-lock", "{\"locked\":false}", s, null);

        for (String path : List.of("/atm/deposit", "/atm/withdraw", "/buck-yourself", "/savings/withdraw")) {
            HttpResponse<String> first = send("POST", "/transactions" + path, "{\"amount\":100}", s, "key" + path);
            HttpResponse<String> replay = send("POST", "/transactions" + path, "{\"amount\":100}", s, "key" + path);

            assertThat(first.statusCode()).as(path).isEqualTo(200);
            assertThat(replay.statusCode()).as(path + " replay").isEqualTo(200);
            assertThat(transactionId(replay)).as(path).isEqualTo(transactionId(first));
        }
        assertThat(checking(s)).isEqualByComparingTo("2500.00");
    }

    @Test
    void shouldRejectKeyReusedForAnotherOperation() {
        Session s = register("Jason Duval");
        Session other = register("Lucia Caminos");
        Session third = register("Cal Hampton");
        send("POST", "/transactions/buck-yourself", "{\"amount\":100}", s, "k");
        send("POST", "/transactions/buckpix", pix(other, 10), s, "p");

        assertProblem(send("POST", "/transactions/buckpix", pix(other, 100), s, "k"), 409, "IDEMPOTENCY_KEY_REUSED");
        assertProblem(send("POST", "/transactions/buck-yourself", "{\"amount\":101}", s, "k"), 409, "IDEMPOTENCY_KEY_REUSED");
        assertProblem(send("POST", "/transactions/buckpix", pix(third, 10), s, "p"), 409, "IDEMPOTENCY_KEY_REUSED");
        assertThat(checking(s)).isEqualByComparingTo("2390.00");
    }

    @Test
    void shouldReplaySimultaneousRequestsWithTheSameKey() {
        Session a = register("Jason Duval");
        Session b = register("Lucia Caminos");

        List<HttpResponse<String>> responses = together(8, i -> request("POST", "/transactions/buckpix", pix(b, 10), a, "same"));

        assertThat(responses).extracting(HttpResponse::statusCode).containsOnly(200);
        assertThat(responses.stream().map(this::transactionId).distinct()).hasSize(1);
        assertThat(checking(a)).isEqualByComparingTo("2490.00");
        assertThat(checking(b)).isEqualByComparingTo("2510.00");
    }

    @Test
    void shouldCompleteSimultaneousTransfersInBothDirections() {
        Session a = register("Jason Duval");
        Session b = register("Lucia Caminos");

        List<HttpResponse<String>> responses = together(12, i -> i % 3 == 0
                ? request("POST", "/transactions/buckpix", pix(a, 10), b, null)
                : request("POST", "/transactions/buckpix", pix(b, 10), a, null));

        assertThat(responses).extracting(HttpResponse::statusCode).containsOnly(200);
        assertThat(checking(a)).isEqualByComparingTo("2460.00");
        assertThat(checking(b)).isEqualByComparingTo("2540.00");
    }

    @Test
    void shouldNeverMarkACreditedPendingAsDeclined() {
        Session s = register("Jason Duval");
        BigDecimal expected = new BigDecimal("2500.00");

        for (int round = 0; round < 15; round++) {
            Account account = accountRepository.findByUserIdWithUser(s.userId()).orElseThrow();
            UUID id = pendingRepository.save(new PendingTransaction(UUID.randomUUID(), account, null, PendingTransaction.Kind.TRANSFER, "Lucia", "lucia",
                    "#FF2E93", BigDecimal.ONE.setScale(2), null, Instant.now())).getId();

            List<HttpResponse<String>> r = together(2, i -> request("POST",
                    "/transactions/pending/" + id + (i == 0 ? "/claim" : "/decline"), null, s, null));

            boolean credited = r.get(0).statusCode() == 200;
            if (credited) {
                expected = expected.add(BigDecimal.ONE);
            }
            assertThat(pendingRepository.findById(id).orElseThrow().getStatus())
                    .isEqualTo(credited ? PendingTransaction.Status.CLAIMED : PendingTransaction.Status.DECLINED);
        }
        assertThat(checking(s)).isEqualByComparingTo(expected);
    }

    @Test
    void shouldLetOnlyTheSenderCancelOverHttp() {
        Session sender = register("Jason Duval");
        Session recipient = register("Lucia Caminos");
        send("POST", "/transactions/atm/payout", "{\"amount\":12500}", recipient, null);
        send("POST", "/transactions/atm/deposit", "{\"amount\":12500}", recipient, null);
        String sent = send("POST", "/transactions/buckpix", pix(recipient, 10), sender, null).body();
        assertThat(JsonPath.<Boolean>read(sent, "$.pending")).isTrue();

        String list = send("GET", "/transactions/pending/sent", null, sender, null).body();
        assertThat(JsonPath.<String>read(list, "$[0].recipientTag")).isEqualTo(recipient.tag());
        String cancel = "/transactions/pending/" + JsonPath.read(list, "$[0].id") + "/cancel";

        assertProblem(send("POST", cancel, null, recipient, null), 404, "PENDING_NOT_FOUND");
        assertThat(send("POST", cancel, null, sender, null).statusCode()).isEqualTo(204);
        assertThat(checking(sender)).isEqualByComparingTo("2500.00");
    }

    @Test
    void shouldKeepTheDescriptionSentByTheClient() {
        Session s = register("Jason Duval");

        String custom = send("POST", "/transactions/atm/deposit", "{\"amount\":1,\"description\":\" Rent \"}", s, null).body();
        String standard = send("POST", "/transactions/atm/deposit", "{\"amount\":1}", s, null).body();

        assertThat(JsonPath.<String>read(custom, "$.transaction.description")).isEqualTo("Rent");
        assertThat(JsonPath.<String>read(standard, "$.transaction.description")).isEqualTo("Cash deposited from pocket via ATM");
    }

    private Session register(String name) {
        String tag = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        HttpResponse<String> r = send("POST", "/auth/register", """
                {"fullName":"%s","email":"%s@buckme.vc","buckTag":"%s","password":"Secret123!"}
                """.formatted(name, tag, tag), null, null);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
        return new Session(UUID.fromString(JsonPath.read(r.body(), "$.user.id")), tag, JsonPath.read(r.body(), "$.token"));
    }

    private static String pix(Session recipient, int amount) {
        return "{\"recipient\":\"@%s\",\"amount\":%d}".formatted(recipient.tag(), amount);
    }

    private BigDecimal checking(Session s) {
        return accountRepository.findByUserIdWithUser(s.userId()).orElseThrow().getCheckingBalance();
    }

    private String transactionId(HttpResponse<String> r) {
        return JsonPath.read(r.body(), "$.transaction.id");
    }

    private static void assertProblem(HttpResponse<String> r, int status, String errorCode) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(r.body(), "$.errorCode")).isEqualTo(errorCode);
        assertThat(JsonPath.<String>read(r.body(), "$.timestamp")).isNotBlank();
    }

    private List<HttpResponse<String>> together(int count, java.util.function.IntFunction<HttpRequest> requests) {
        List<CompletableFuture<HttpResponse<String>>> calls = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            calls.add(http.sendAsync(requests.apply(i), HttpResponse.BodyHandlers.ofString()));
        }
        return calls.stream().map(CompletableFuture::join).toList();
    }

    private HttpResponse<String> send(String method, String path, String body, Session s, String key) {
        return http.sendAsync(request(method, path, body, s, key), HttpResponse.BodyHandlers.ofString()).join();
    }

    private HttpRequest request(String method, String path, String body, Session s, String key) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
                .version(HttpClient.Version.HTTP_1_1)
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (s != null) {
            b.header("Authorization", "Bearer " + s.token());
        }
        if (key != null) {
            b.header("Idempotency-Key", key);
        }
        return b.build();
    }
}
