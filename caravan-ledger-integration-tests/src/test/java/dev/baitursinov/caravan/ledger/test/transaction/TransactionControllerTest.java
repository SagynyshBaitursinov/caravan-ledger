package dev.baitursinov.caravan.ledger.test.transaction;

import dev.baitursinov.caravan.ledger.account.entity.AccountRepository;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.api.AccountController.AccountResponse;
import dev.baitursinov.caravan.ledger.api.AccountController.OpenAccountResponse;
import dev.baitursinov.caravan.ledger.api.TransactionController.StartTransactionResponse;
import dev.baitursinov.caravan.ledger.api.TransactionController.TransactionResponse;
import dev.baitursinov.caravan.ledger.test.AbstractSpringBootTest;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionStatus;
import org.joda.money.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static dev.baitursinov.caravan.ledger.common.value.Direction.CREDIT;
import static dev.baitursinov.caravan.ledger.common.value.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;

class TransactionControllerTest extends AbstractSpringBootTest {

  @Autowired
  JsonMapper jsonMapper;

  @Autowired
  AccountRepository accountRepository;

  @Test
  void transferMovesMoneyBetweenAccounts() {
    var from = openAccount("EUR", true);
    var to = openAccount("EUR", false);

    var result = startTransaction(transfer("EUR", from, to, "100.50"));

    assertThat(result).hasStatus(HttpStatus.CREATED);
    var transactionId = read(result, StartTransactionResponse.class).transactionId();
    assertThat(result).headers().hasValue("Location", "/transactions/" + transactionId);

    awaitEventually(() -> assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.COMPLETED));
    awaitEventually(() -> {
      assertThat(getAccount(from).balance()).isEqualTo(Money.parse("EUR -100.50"));
      assertThat(getAccount(to).balance()).isEqualTo(Money.parse("EUR 100.50"));
    });

    var transaction = getTransaction(transactionId);
    var amount = Money.parse("EUR 100.50");
    assertThat(transaction.startTimestamp()).isNotNull();
    assertThat(transaction.abortedReason()).isNull();
    assertThat(transaction.legs()).containsExactlyInAnyOrder(
        TransactionLeg.of(AccountId.of(from), DEBIT, amount),
        TransactionLeg.of(AccountId.of(to), CREDIT, amount));
  }

  @Test
  void repeatedStartWithSameLegsMovesMoneyOnce() {
    var from = openAccount("EUR", true);
    var to = openAccount("EUR", false);
    var transactionId = UUID.randomUUID().toString();
    var body = transfer("EUR", from, to, "7.00");

    var first = startTransaction(transactionId, body);
    var second = startTransaction(transactionId, body);

    assertThat(first).hasStatus(HttpStatus.CREATED);
    assertThat(second).hasStatus(HttpStatus.CREATED);
    assertThat(read(second, StartTransactionResponse.class).transactionId()).isEqualTo(transactionId);
    assertThat(second).headers().hasValue("Location", "/transactions/" + transactionId);

    awaitEventually(() -> assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.COMPLETED));
    assertThat(startTransaction(transactionId, body)).hasStatus(HttpStatus.CREATED);
    awaitEventually(() -> {
      assertThat(getAccount(from).balance()).isEqualTo(Money.parse("EUR -7.00"));
      assertThat(getAccount(to).balance()).isEqualTo(Money.parse("EUR 7.00"));
    });
  }

  @Test
  void repeatedStartWithDifferentLegsIsConflict() {
    var from = openAccount("EUR", true);
    var to = openAccount("EUR", false);
    var transactionId = UUID.randomUUID().toString();
    assertThat(startTransaction(transactionId, transfer("EUR", from, to, "1"))).hasStatus(HttpStatus.CREATED);

    var result = startTransaction(transactionId, transfer("EUR", from, to, "2"));

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    assertThat(result).bodyJson().extractingPath("$.detail").asString().contains("already exists");
  }

  @Test
  void nonUuidTransactionIdIsRejected() {
    var result = startTransaction("not-a-uuid", transfer("EUR", "a", "b", "1"));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.detail").asString().contains("transactionId");
  }

  @Test
  void legAmountsAreReturnedAsAmountAndCurrency() {
    var from = openAccount("EUR", true);
    var to = openAccount("EUR", false);
    var transactionId = read(
        startTransaction(transfer("EUR", from, to, "12.34")),
        StartTransactionResponse.class).transactionId();

    var result = mvc.get().uri("/transactions/{id}", transactionId).exchange();

    assertThat(result).bodyJson().isLenientlyEqualTo("""
        {
          "legs": [
            {"amount": {"amount": 12.34, "currency": "EUR"}},
            {"amount": {"amount": 12.34, "currency": "EUR"}}
          ]
        }""");
  }

  @Test
  void transfersInParallelFromOneAccountAreAllSettled() throws Exception {
    int transferCount = 20;
    var from = openAccount("CHF", true);
    var receivers = IntStream.range(0, transferCount)
        .mapToObj(_ -> openAccount("CHF", false))
        .toList();

    List<MvcTestResult> results = new ArrayList<>();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var futures = receivers.stream()
          .map(to -> executor.submit(() -> startTransaction(transfer("CHF", from, to, "5"))))
          .toList();
      for (var future : futures) {
        results.add(future.get());
      }
    }

    results.forEach(result -> assertThat(result).hasStatus(HttpStatus.CREATED));
    receivers.forEach(to -> awaitEventually(() ->
        assertThat(getAccount(to).balance()).isEqualTo(Money.parse("CHF 5"))));
    awaitEventually(() ->
        assertThat(getAccount(from).balance()).isEqualTo(Money.parse("CHF " + -5 * transferCount)));
    assertThat(getAccount(from).availableBalance()).isEqualTo(Money.parse("CHF " + -5 * transferCount));
  }

  @Test
  void transfersInParallelWithoutFundsAreAllAbortedAndRejected() throws Exception {
    int transferCount = 20;
    var from = openAccount("GBP", false);
    var receivers = IntStream.range(0, transferCount)
        .mapToObj(_ -> openAccount("GBP", false))
        .toList();

    List<String> transactionIds = new ArrayList<>();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var futures = receivers.stream()
          .map(to -> executor.submit(() -> startTransaction(transfer("GBP", from, to, "5"))))
          .toList();
      for (var future : futures) {
        transactionIds.add(read(future.get(), StartTransactionResponse.class).transactionId());
      }
    }

    transactionIds.forEach(transactionId -> awaitEventually(() -> {
      assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.ABORTED);
      assertThat(accountRepository.findBy(from).orElseThrow()
          .hasRejectedTransaction(TransactionId.of(transactionId))).isTrue();
    }));
    assertThat(getAccount(from).balance()).isEqualTo(Money.parse("GBP 0"));
    assertThat(getAccount(from).availableBalance()).isEqualTo(Money.parse("GBP 0"));
  }

  @Test
  void transferWithoutFundsIsAborted() {
    var from = openAccount("USD", false);
    var to = openAccount("USD", false);

    var transactionId = read(
        startTransaction(transfer("USD", from, to, "1")),
        StartTransactionResponse.class).transactionId();

    awaitEventually(() -> assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.ABORTED));
    assertThat(getTransaction(transactionId).abortedReason()).contains("rejected reservation of balance");
    assertThat(getAccount(to).balance()).isEqualTo(Money.parse("USD 0"));
  }

  @Test
  void transferToUnknownAccountIsAborted() {
    var from = openAccount("USD", true);

    var result = startTransaction(transfer("USD", from, "unknown", "1"));

    assertThat(result).hasStatus(HttpStatus.CREATED);
    var transactionId = read(result, StartTransactionResponse.class).transactionId();
    awaitEventually(() -> assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.ABORTED));
    assertThat(getTransaction(transactionId).abortedReason()).isEqualTo("accountId=unknown does not exist");
    assertThat(getAccount(from).balance()).isEqualTo(Money.parse("USD 0"));
  }

  @Test
  void transferFromUnknownAccountIsAborted() {
    var to = openAccount("USD", false);

    var transactionId = read(
        startTransaction(transfer("USD", "unknown", to, "1")),
        StartTransactionResponse.class).transactionId();

    awaitEventually(() -> assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.ABORTED));
    assertThat(getTransaction(transactionId).abortedReason()).isEqualTo("accountId=unknown does not exist");
    assertThat(getAccount(to).balance()).isEqualTo(Money.parse("USD 0"));
  }

  @Test
  void transferInOtherCurrencyThanAccountIsAborted() {
    var from = openAccount("USD", false);
    var to = openAccount("EUR", false);

    var transactionId = read(
        startTransaction(transfer("USD", from, to, "1")),
        StartTransactionResponse.class).transactionId();

    awaitEventually(() -> assertThat(getTransaction(transactionId).status()).isEqualTo(TransactionStatus.ABORTED));
    assertThat(getTransaction(transactionId).abortedReason())
        .isEqualTo("accountId=%s currency does not match".formatted(to));
    awaitEventually(() -> assertThat(accountRepository.findBy(from).orElseThrow()
        .hasRolledBackTransaction(TransactionId.of(transactionId))).isTrue());
  }

  @Test
  void invalidTransactionsAreRejected() {
    assertRejected(transfer("XYZ", "a", "b", "1"), "malformed");
    assertRejected(transfer("USD", "a", "b", "1.001"), "malformed");
    assertRejected("""
        {
          "legs": [
            {"accountId": "a", "direction": "DEBIT", "amount": {"amount": 2, "currency": "USD"}},
            {"accountId": "b", "direction": "CREDIT", "amount": {"amount": 1, "currency": "USD"}}
          ]
        }""", "sum up to zero");
    assertRejected("""
        {
          "legs": [
            {"accountId": "a", "direction": "DEBIT", "amount": {"amount": 1, "currency": "USD"}},
            {"accountId": "b", "direction": "CREDIT", "amount": {"amount": 1, "currency": "EUR"}}
          ]
        }""", "one currency");
  }

  @Test
  void everyArgumentIsRequired() {
    assertRejected("{}", "legs must not be empty");
    assertRejected("""
        {"legs": []}""", "legs must not be empty");
    assertRejected("""
        {"legs": [null]}""", "legs[0] must not be null");
    assertRejected("""
            {"legs": [{"direction": "DEBIT", "amount": {"amount": 1, "currency": "USD"}}]}""",
        "legs[0].accountId must not be blank");
    assertRejected("""
            {"legs": [{"accountId": "a", "amount": {"amount": 1, "currency": "USD"}}]}""",
        "legs[0].direction must not be null");
    assertRejected("""
            {"legs": [{"accountId": "a", "direction": "DEBIT"}]}""",
        "legs[0].amount must not be null");
    assertRejected("""
            {"legs": [{"accountId": "a", "direction": "DEBIT", "amount": {"currency": "USD"}}]}""",
        "malformed");
    assertRejected("""
            {"legs": [{"accountId": "a", "direction": "DEBIT", "amount": {"amount": 1}}]}""",
        "malformed");
  }

  @Test
  void amountMustBePositive() {
    assertRejected(transfer("USD", "a", "b", "-1"), "amount must be positive");
    assertRejected(transfer("USD", "a", "b", "0"), "amount must be positive");
  }

  @Test
  void malformedBodyIsRejected() {
    assertRejected("{", "malformed");
    assertRejected("""
        {"legs": [{"accountId": "a", "direction": "OTHER", "amount": {"amount": 1, "currency": "USD"}}]}""", "malformed");
    assertRejected("""
        {"legs": [{"accountId": "a", "direction": "DEBIT", "amount": 1}]}""", "malformed");
  }

  @Test
  void unknownTransactionIsNotFound() {
    assertThat(mvc.get().uri("/transactions/{id}", "unknown")).hasStatus(HttpStatus.NOT_FOUND);
  }

  private void assertRejected(String body,
                              String detail) {
    var result = startTransaction(body);
    assertThat(result).as(body).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).as(body).bodyJson().extractingPath("$.detail").asString().contains(detail);
  }

  private static String transfer(String currency,
                                 String from,
                                 String to,
                                 String amount) {
    return """
        {
          "legs": [
            {"accountId": "%1$s", "direction": "DEBIT", "amount": {"amount": %3$s, "currency": "%4$s"}},
            {"accountId": "%2$s", "direction": "CREDIT", "amount": {"amount": %3$s, "currency": "%4$s"}}
          ]
        }"""
        .formatted(from, to, amount, currency);
  }

  private String openAccount(String currency,
                             boolean overdraftAllowed) {
    var result = mvc.post().uri("/accounts")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"currency": "%s", "overdraftAllowed": %s}""".formatted(currency, overdraftAllowed))
        .exchange();
    assertThat(result).hasStatus(HttpStatus.CREATED);
    return read(result, OpenAccountResponse.class).accountId();
  }

  private MvcTestResult startTransaction(String body) {
    return startTransaction(UUID.randomUUID().toString(), body);
  }

  private MvcTestResult startTransaction(String transactionId, String body) {
    return mvc.put().uri("/transactions/{id}", transactionId)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .exchange();
  }

  private TransactionResponse getTransaction(String transactionId) {
    var result = mvc.get().uri("/transactions/{id}", transactionId).exchange();
    assertThat(result).hasStatusOk();
    return read(result, TransactionResponse.class);
  }

  private AccountResponse getAccount(String accountId) {
    var result = mvc.get().uri("/accounts/{id}", accountId).exchange();
    assertThat(result).hasStatusOk();
    return read(result, AccountResponse.class);
  }

  private <T> T read(MvcTestResult result, Class<T> type) {
    return jsonMapper.readValue(result.getResponse().getContentAsByteArray(), type);
  }
}
