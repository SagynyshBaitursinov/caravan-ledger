package dev.baitursinov.caravan.ledger.transaction;

import dev.baitursinov.caravan.ledger.account.entity.Account;
import dev.baitursinov.caravan.ledger.account.entity.AccountRepository;
import dev.baitursinov.caravan.ledger.account.service.AccountService;
import dev.baitursinov.caravan.ledger.account.value.AccountOpeningDetails;
import dev.baitursinov.caravan.ledger.common.EntityNotYetVisibleException;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.entity.TransactionRepository;
import dev.baitursinov.caravan.ledger.transaction.service.TransactionService;
import dev.baitursinov.caravan.ledger.transaction.service.clearing.TransactionClearingService;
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
import static org.joda.money.CurrencyUnit.EUR;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionClearingServiceTest {

  private static final Money FIVE = Money.of(DEFAULT_CURRENCY, 5);

  private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
  private final AccountRepository accountRepository = mock(AccountRepository.class);
  private final AccountService accountService = new AccountService(accountRepository);
  private final TransactionClearingService service = new TransactionClearingService(
      new TransactionService(transactionRepository),
      accountService);

  private final Account from = Account.open(false);
  private final Account to = Account.open(false);
  private final Transaction transaction = Transaction.start(
      TransactionId.random(),
      ZonedDateTime.now(),
      List.of(
          TransactionLeg.of(from.id(), DEBIT, FIVE),
          TransactionLeg.of(to.id(), CREDIT, FIVE)));

  @Test
  void rejectionIsSavedOnAccountBeforeAborting() {
    when(transactionRepository.findBy(transaction.id().value())).thenReturn(Optional.of(transaction));
    givenOpened(from);
    givenOpened(to);
    when(accountRepository.findBy(from.id().value())).thenReturn(Optional.of(from));

    service.clear(transaction.id());

    var inOrder = inOrder(accountRepository, transactionRepository);
    inOrder.verify(accountRepository).save(from);
    inOrder.verify(transactionRepository).save(transaction);
    assertThat(from.hasRejectedTransaction(transaction.id())).isTrue();
    assertThat(transaction.isAborted()).isTrue();
    assertThat(transaction.abortedReason()).contains("rejected reservation of balance");
  }

  @Test
  void overdraftAccountIsNotLoadedForClearing() {
    var overdraft = Account.open(true);
    var overdraftTransaction = Transaction.start(
        TransactionId.random(),
        ZonedDateTime.now(),
        List.of(
            TransactionLeg.of(overdraft.id(), DEBIT, FIVE),
            TransactionLeg.of(to.id(), CREDIT, FIVE)));
    when(transactionRepository.findBy(overdraftTransaction.id().value())).thenReturn(Optional.of(overdraftTransaction));
    givenOpened(overdraft);
    givenOpened(to);

    service.clear(overdraftTransaction.id());

    verify(accountRepository, never()).findBy(overdraft.id().value());
    verify(accountRepository, never()).save(any());
    assertThat(overdraftTransaction.isCompleted()).isTrue();
  }

  @Test
  void missingAccountAbortsBeforeAnyDebitIsCleared() {
    when(transactionRepository.findBy(transaction.id().value())).thenReturn(Optional.of(transaction));
    givenOpened(from);

    service.clear(transaction.id());

    verify(accountRepository, never()).save(any());
    assertThat(transaction.isAborted()).isTrue();
    assertThat(transaction.abortedReason()).isEqualTo("accountId=%s does not exist".formatted(to.id()));
  }

  @Test
  void accountInOtherCurrencyAbortsBeforeAnyDebitIsCleared() {
    when(transactionRepository.findBy(transaction.id().value())).thenReturn(Optional.of(transaction));
    givenOpened(from);
    when(accountRepository.findOpeningDetails(to.id()))
        .thenReturn(Optional.of(new AccountOpeningDetails(false, EUR)));

    service.clear(transaction.id());

    verify(accountRepository, never()).save(any());
    assertThat(transaction.isAborted()).isTrue();
    assertThat(transaction.abortedReason())
        .isEqualTo("accountId=%s currency does not match".formatted(to.id()));
  }

  @Test
  void accountNotVisibleYetFailsClearingWithoutAborting() {
    when(transactionRepository.findBy(transaction.id().value())).thenReturn(Optional.of(transaction));
    givenOpened(from);
    givenOpened(to);
    when(accountRepository.exists(from.id().value())).thenReturn(true);

    assertThatThrownBy(() -> service.clear(transaction.id()))
        .isInstanceOf(EntityNotYetVisibleException.class);
    assertThat(transaction.isAborted()).isFalse();
    verify(transactionRepository, never()).save(any());
  }

  @Test
  void accountNotVisibleYetFailsRollback() {
    when(transactionRepository.findBy(transaction.id().value())).thenReturn(Optional.of(transaction));
    when(accountRepository.exists(from.id().value())).thenReturn(true);

    assertThatThrownBy(() -> service.rollback(transaction.id()))
        .isInstanceOf(EntityNotYetVisibleException.class);
  }

  @Test
  void missingAccountIsSkippedOnRollback() {
    when(transactionRepository.findBy(transaction.id().value())).thenReturn(Optional.of(transaction));
    when(accountRepository.exists(from.id().value())).thenReturn(false);

    service.rollback(transaction.id());

    verify(accountRepository, never()).save(any());
  }

  private void givenOpened(Account account) {
    when(accountRepository.findOpeningDetails(account.id()))
        .thenReturn(Optional.of(new AccountOpeningDetails(account.isOverdraftAllowed(), account.getCurrencyUnit())));
  }
}
