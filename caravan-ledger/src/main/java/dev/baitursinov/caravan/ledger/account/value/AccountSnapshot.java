package dev.baitursinov.caravan.ledger.account.value;

import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import org.joda.money.Money;

import java.util.List;
import java.util.Set;

public record AccountSnapshot(boolean overdraftAllowed,
                              Money balance,
                              List<ReservationDetails> balanceReservations,
                              Set<TransactionId> rejectedTransactions,
                              Set<TransactionId> settledTransactions,
                              Set<TransactionId> rolledBackTransactions) {
}
