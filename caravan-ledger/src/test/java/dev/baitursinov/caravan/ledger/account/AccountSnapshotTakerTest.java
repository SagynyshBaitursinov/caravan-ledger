package dev.baitursinov.caravan.ledger.account;

import dev.baitursinov.caravan.ledger.account.entity.Account;
import dev.baitursinov.caravan.ledger.account.entity.AccountSnapshotTaker;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.account.value.AccountSnapshot;
import dev.baitursinov.caravan.ledger.common.value.Direction;
import dev.baitursinov.caravan.ledger.config.jackson.JacksonConfiguration;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import org.joda.money.Money;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.ZonedDateTime;
import java.util.List;

import static dev.baitursinov.caravan.ledger.common.value.Direction.CREDIT;
import static dev.baitursinov.caravan.ledger.common.value.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.joda.money.CurrencyUnit.EUR;

class AccountSnapshotTakerTest {

  private static final JsonMapper JSON_MAPPER = new JacksonConfiguration().jsonMapper();
  private static final Money TEN = Money.of(EUR, 10);
  private static final Money FIVE = Money.of(EUR, 5);

  private final AccountSnapshotTaker snapshotTaker = new AccountSnapshotTaker();
  private final AccountId otherAccountId = AccountId.random();

  @Test
  void recreatesAccountFromSerializedSnapshot() {
    var account = Account.open(false, EUR);
    var settled = transaction(account, CREDIT, TEN);
    var reserved = transaction(account, DEBIT, FIVE);
    var rejected = transaction(account, DEBIT, TEN);
    var rolledBack = transaction(account, DEBIT, FIVE);
    account.settle(settled);
    account.reserve(reserved);
    account.reserve(rejected);
    account.rollback(rolledBack);

    var recreated = snapshotTaker.recreateFromSnapshot(
        account.entityReference(),
        serializedAndDeserialized(snapshotTaker.takeSnapshot(account)));

    assertThat(recreated.id()).isEqualTo(account.id());
    assertThat(recreated.isOverdraftAllowed()).isFalse();
    assertThat(recreated.getCurrencyUnit()).isEqualTo(EUR);
    assertThat(recreated.balance()).isEqualTo(TEN);
    assertThat(recreated.reservedBalance()).isEqualTo(FIVE);
    assertThat(recreated.availableBalance()).isEqualTo(FIVE);
    assertThat(recreated.hasSettledTransaction(settled.id())).isTrue();
    assertThat(recreated.hasReservedTransaction(reserved.id())).isTrue();
    assertThat(recreated.hasRejectedTransaction(rejected.id())).isTrue();
    assertThat(recreated.hasRolledBackTransaction(rolledBack.id())).isTrue();
  }

  @Test
  void recreatedAccountKeepsItsRules() {
    var account = Account.open(false, EUR);
    var reserved = transaction(account, DEBIT, FIVE);
    var rolledBack = transaction(account, DEBIT, FIVE);
    account.settle(transaction(account, CREDIT, TEN));
    account.reserve(reserved);
    account.rollback(rolledBack);

    var recreated = snapshotTaker.recreateFromSnapshot(
        account.entityReference(),
        serializedAndDeserialized(snapshotTaker.takeSnapshot(account)));

    recreated.reserve(rolledBack);
    recreated.settle(reserved);

    assertThat(recreated.hasReservedTransaction(rolledBack.id())).isFalse();
    assertThat(recreated.balance()).isEqualTo(FIVE);
    assertThat(recreated.reservedBalance()).isEqualTo(Money.zero(EUR));
  }

  @Test
  void recreatesOverdraftAccount() {
    var account = Account.open(true, EUR);
    account.settle(transaction(account, DEBIT, TEN));

    var recreated = snapshotTaker.recreateFromSnapshot(
        account.entityReference(),
        serializedAndDeserialized(snapshotTaker.takeSnapshot(account)));

    assertThat(recreated.isOverdraftAllowed()).isTrue();
    assertThat(recreated.balance()).isEqualTo(TEN.negated());
  }

  private static AccountSnapshot serializedAndDeserialized(AccountSnapshot snapshot) {
    return JSON_MAPPER.readValue(JSON_MAPPER.writeValueAsString(snapshot), AccountSnapshot.class);
  }

  private Transaction transaction(Account target, Direction direction, Money amount) {
    Direction opposite = direction == CREDIT ? DEBIT : CREDIT;
    return Transaction.start(
        TransactionId.random(),
        ZonedDateTime.now(),
        List.of(
            TransactionLeg.of(target.id(), direction, amount),
            TransactionLeg.of(otherAccountId, opposite, amount)));
  }
}
