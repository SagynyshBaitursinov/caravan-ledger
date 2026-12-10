package dev.baitursinov.caravan.ledger.transaction;

import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.transaction.entity.TransactionRepository;
import dev.baitursinov.caravan.ledger.transaction.service.TransactionService;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import org.joda.money.Money;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.baitursinov.caravan.ledger.account.entity.Account.DEFAULT_CURRENCY;
import static dev.baitursinov.caravan.ledger.common.value.Direction.CREDIT;
import static dev.baitursinov.caravan.ledger.common.value.Direction.DEBIT;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TransactionServiceTest {

  private static final Money FIVE = Money.of(DEFAULT_CURRENCY, 5);

  private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
  private final TransactionService service = new TransactionService(transactionRepository);

  @Test
  void transactionOnUnknownAccountsIsStarted() {
    var transaction = service.start(List.of(
        TransactionLeg.of(AccountId.random(), DEBIT, FIVE),
        TransactionLeg.of(AccountId.random(), CREDIT, FIVE)));

    verify(transactionRepository).save(transaction);
  }
}
