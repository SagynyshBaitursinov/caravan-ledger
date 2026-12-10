package dev.baitursinov.caravan.ledger.transaction.service.clearing;

import dev.baitursinov.caravan.ledger.account.service.AccountService;
import dev.baitursinov.caravan.ledger.account.value.AccountOpeningDetails;
import dev.baitursinov.caravan.ledger.transaction.service.TransactionService;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

import static dev.baitursinov.caravan.ledger.common.value.Direction.DEBIT;

@Service
@RequiredArgsConstructor
public class TransactionClearingService {

  private final TransactionService transactionService;
  private final AccountService accountService;

  public void clear(TransactionId transactionId) {
    var transaction = transactionService.get(transactionId);
    if (transaction.isAborted() || transaction.isCompleted()) {
      return;
    }

    List<TransactionLeg> legsRequiringBalanceReservation = new ArrayList<>();
    for (TransactionLeg leg : transaction.legs()) {
      var accountOpeningDetails = accountService.findOpeningDetails(leg.accountId());
      if (accountOpeningDetails.isEmpty()) {
        transactionService.abort(transaction, "accountId=%s does not exist".formatted(leg.accountId()));
        return;
      }
      if (!haveSameCurrencies(leg, accountOpeningDetails.get())) {
        transactionService.abort(transaction, "accountId=%s currency does not match".formatted(leg.accountId()));
        return;
      }

      if (leg.direction() == DEBIT
          && !accountOpeningDetails.get().overdraftAllowed()) {
        legsRequiringBalanceReservation.add(leg);
      }
    }

    for (TransactionLeg leg : legsRequiringBalanceReservation) {
      boolean hasReservedBalance
          = accountService.reserveBalance(leg.accountId(), transaction);
      if (!hasReservedBalance) {
        transactionService.abort(
            transaction,
            "accountId=%s rejected reservation of balance".formatted(leg.accountId()));
        return;
      }
    }

    transactionService.complete(transaction);
  }

  private boolean haveSameCurrencies(TransactionLeg leg,
                                     AccountOpeningDetails accountOpeningDetails) {
    var accountCurrency = accountOpeningDetails.currency();
    var legCurrency = leg.amount().getCurrencyUnit();
    return accountCurrency.equals(legCurrency);
  }

  public void rollback(TransactionId transactionId) {
    var transaction = transactionService.get(transactionId);

    // Every debit leg is rolled back, even those never reserved,
    // so a reserve command replaying can no longer succeed.
    // Credits reserve nothing, so there is nothing to release
    for (TransactionLeg leg : transaction.debitLegs()) {
      accountService.rollback(leg.accountId(), transaction);
    }
  }
}
