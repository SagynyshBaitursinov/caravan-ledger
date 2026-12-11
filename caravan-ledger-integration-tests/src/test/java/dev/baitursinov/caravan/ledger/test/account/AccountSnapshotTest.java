package dev.baitursinov.caravan.ledger.test.account;

import dev.baitursinov.caravan.entity.EntityReference;
import dev.baitursinov.caravan.event.sourcing.snapshot.SnapshotStore;
import dev.baitursinov.caravan.ledger.account.entity.Account;
import dev.baitursinov.caravan.ledger.account.service.AccountService;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.account.value.AccountSnapshot;
import dev.baitursinov.caravan.ledger.common.value.Direction;
import dev.baitursinov.caravan.ledger.test.AbstractSpringBootTest;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import org.joda.money.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.ZonedDateTime;
import java.util.List;

import static dev.baitursinov.caravan.ledger.account.entity.AccountSnapshotTaker.FREQUENCY_OF_SNAPSHOTS;
import static dev.baitursinov.caravan.ledger.common.value.Direction.CREDIT;
import static dev.baitursinov.caravan.ledger.common.value.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;

class AccountSnapshotTest extends AbstractSpringBootTest {

  @Autowired
  AccountService accountService;

  @Autowired
  SnapshotStore snapshotStore;

  @Test
  void accountSnapshotIsTakenEveryFrequencyOfSnapshotsEvents() {
    var accountId = accountService.open(false, ZERO.getCurrencyUnit()).id();

    // opened is version 1, each settlement adds one event
    for (int version = 2; version <= FREQUENCY_OF_SNAPSHOTS; version++) {
      accountService.settle(accountId, transaction(accountId, CREDIT, TEN));
    }
    var reserved = transaction(accountId, DEBIT, FIVE);
    accountService.reserveBalance(accountId, reserved);

    var entityReference = new EntityReference(Account.ENTITY_NAME, accountId.value());
    assertThat(snapshotStore.load(entityReference, AccountSnapshot.class))
        .hasValueSatisfying(snapshot -> {
          assertThat(snapshot.version()).isEqualTo(FREQUENCY_OF_SNAPSHOTS);
          assertThat(snapshot.payload().balance()).isEqualTo(TEN.multipliedBy(FREQUENCY_OF_SNAPSHOTS - 1));
          assertThat(snapshot.payload().balanceReservations()).isEmpty();
        });

    Account account = accountService.get(accountId);
    assertThat(account.version()).isEqualTo(FREQUENCY_OF_SNAPSHOTS + 1);
    assertThat(account.balance()).isEqualTo(TEN.multipliedBy(FREQUENCY_OF_SNAPSHOTS - 1));
    assertThat(account.reservedBalance()).isEqualTo(FIVE);
    assertThat(account.hasReservedTransaction(reserved.id())).isTrue();
  }

  private static Transaction transaction(AccountId accountId, Direction direction, Money amount) {
    Direction opposite = direction == CREDIT ? DEBIT : CREDIT;
    return Transaction.start(
        TransactionId.random(),
        ZonedDateTime.now(),
        List.of(
            TransactionLeg.of(accountId, direction, amount),
            TransactionLeg.of(AccountId.random(), opposite, amount)));
  }
}
