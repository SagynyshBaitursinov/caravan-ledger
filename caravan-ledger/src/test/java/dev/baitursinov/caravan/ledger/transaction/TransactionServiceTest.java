package dev.baitursinov.caravan.ledger.transaction;

import dev.baitursinov.caravan.event.producer.DuplicateEventProductionException;
import dev.baitursinov.caravan.event.sourcing.EventSourcedRepositoryException;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.common.EntityNotYetVisibleException;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.entity.TransactionRepository;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionAlreadyExistsException;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionNotFoundException;
import dev.baitursinov.caravan.ledger.transaction.service.TransactionService;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import org.joda.money.Money;
import org.junit.jupiter.api.Test;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static dev.baitursinov.caravan.ledger.account.entity.Account.DEFAULT_CURRENCY;
import static dev.baitursinov.caravan.ledger.common.value.Direction.CREDIT;
import static dev.baitursinov.caravan.ledger.common.value.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionServiceTest {

  private static final Money FIVE = Money.of(DEFAULT_CURRENCY, 5);

  private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
  private final TransactionService service = new TransactionService(transactionRepository);

  @Test
  void transactionOnUnknownAccountsIsStarted() {
    var transactionId = TransactionId.random();

    var transaction = service.start(transactionId, legs());

    assertThat(transaction.id()).isEqualTo(transactionId);
    verify(transactionRepository).save(transaction);
  }

  @Test
  void repeatedStartWithSameLegsReturnsExistingTransaction() {
    var existing = Transaction.start(TransactionId.random(), ZonedDateTime.now(), legs());
    alreadySaved(existing);

    var transaction = service.start(existing.id(), List.copyOf(existing.legs()));

    assertThat(transaction).isSameAs(existing);
  }

  @Test
  void repeatedStartWithDifferentLegsFails() {
    var existing = Transaction.start(TransactionId.random(), ZonedDateTime.now(), legs());
    alreadySaved(existing);

    assertThatThrownBy(() -> service.start(existing.id(), legs()))
        .isInstanceOf(TransactionAlreadyExistsException.class);
  }

  @Test
  void repeatedStartOfNotYetVisibleTransactionFailsRetriably() {
    var transactionId = TransactionId.random();
    doThrow(duplicate()).when(transactionRepository).save(any());
    when(transactionRepository.exists(transactionId.value())).thenReturn(true);

    assertThatThrownBy(() -> service.start(transactionId, legs()))
        .isInstanceOf(EntityNotYetVisibleException.class);
  }

  @Test
  void transactionNotVisibleYetFailsGetRetriably() {
    var transactionId = TransactionId.random();
    when(transactionRepository.exists(transactionId.value())).thenReturn(true);

    assertThatThrownBy(() -> service.get(transactionId))
        .isInstanceOf(EntityNotYetVisibleException.class);
  }

  @Test
  void missingTransactionIsNotFound() {
    var transactionId = TransactionId.random();

    assertThatThrownBy(() -> service.get(transactionId))
        .isInstanceOf(TransactionNotFoundException.class);
  }

  private void alreadySaved(Transaction existing) {
    doThrow(duplicate()).when(transactionRepository).save(any());
    when(transactionRepository.findBy(existing.entityId())).thenReturn(Optional.of(existing));
  }

  private static EventSourcedRepositoryException duplicate() {
    return new EventSourcedRepositoryException(
        "Cannot modify one entity in parallel",
        new DuplicateEventProductionException("duplicate"));
  }

  private static List<TransactionLeg> legs() {
    return List.of(
        TransactionLeg.of(AccountId.random(), DEBIT, FIVE),
        TransactionLeg.of(AccountId.random(), CREDIT, FIVE));
  }
}
