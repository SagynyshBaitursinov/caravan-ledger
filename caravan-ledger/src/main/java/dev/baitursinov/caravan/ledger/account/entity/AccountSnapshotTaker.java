package dev.baitursinov.caravan.ledger.account.entity;

import dev.baitursinov.caravan.entity.EntityReference;
import dev.baitursinov.caravan.event.sourcing.snapshot.SnapshotTaker;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.account.value.AccountSnapshot;
import dev.baitursinov.caravan.ledger.account.value.ReservationDetails;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class AccountSnapshotTaker extends SnapshotTaker<Account, AccountSnapshot> {

  public static final int FREQUENCY_OF_SNAPSHOTS = 50;

  public AccountSnapshotTaker() {
    super(Account.class, AccountSnapshot.class);
  }

  @Override
  public AccountSnapshot takeSnapshot(Account account) {
    return new AccountSnapshot(
        account.overdraftAllowed,
        account.balance(),
        account.balanceReservations.entrySet().stream()
            .map(reservation -> new ReservationDetails(reservation.getKey(), reservation.getValue()))
            .toList(),
        Set.copyOf(account.rejectedTransactions),
        Set.copyOf(account.settledTransactions),
        Set.copyOf(account.rolledBackTransactions));
  }

  @Override
  public Account recreateFromSnapshot(EntityReference entityReference,
                                      AccountSnapshot snapshot) {
    var account = new Account(AccountId.of(entityReference.entityId()));
    account.overdraftAllowed = snapshot.overdraftAllowed();
    account.balance = snapshot.balance();
    snapshot.balanceReservations().forEach(reservation ->
        account.balanceReservations.put(reservation.transactionId(), reservation.amount()));
    account.rejectedTransactions.addAll(snapshot.rejectedTransactions());
    account.settledTransactions.addAll(snapshot.settledTransactions());
    account.rolledBackTransactions.addAll(snapshot.rolledBackTransactions());
    return account;
  }

  @Override
  public int frequencyOfSnapshots() {
    return FREQUENCY_OF_SNAPSHOTS;
  }
}
