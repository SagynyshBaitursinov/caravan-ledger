package dev.baitursinov.caravan.ledger.account.service;

import dev.baitursinov.caravan.ledger.account.entity.Account;
import dev.baitursinov.caravan.ledger.account.entity.AccountRepository;
import dev.baitursinov.caravan.ledger.account.exception.AccountNotFoundException;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.account.value.AccountOpeningDetails;
import dev.baitursinov.caravan.ledger.common.RetryOnConcurrentModification;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.joda.money.CurrencyUnit;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AccountService {

  private final AccountRepository accountRepository;

  public Account get(AccountId accountId) {
    return accountRepository.findBy(accountId.value())
        .orElseThrow(() -> new AccountNotFoundException(accountId));
  }

  public Optional<AccountOpeningDetails> findOpeningDetails(AccountId accountId) {
    return accountRepository.findOpeningDetails(accountId);
  }

  public Account open(boolean overdraftAllowed,
                      CurrencyUnit currency) {
    var account = Account.open(overdraftAllowed, currency);
    accountRepository.save(account);
    return account;
  }

  @RetryOnConcurrentModification
  public boolean reserveBalance(AccountId accountId, Transaction transaction) {
    var account = get(accountId);
    account.reserve(transaction);
    accountRepository.save(account);
    return account.hasReservedTransaction(transaction.id());
  }

  @RetryOnConcurrentModification
  public void settle(AccountId accountId, Transaction transaction) {
    var account = get(accountId);
    account.settle(transaction);
    accountRepository.save(account);
  }

  @RetryOnConcurrentModification
  public void rollback(AccountId accountId, Transaction transaction) {
    var found = accountRepository.findBy(accountId.value());
    // repository.exists is read-consistent, in case found is empty due to eventual consistency
    if (found.isEmpty() && !accountRepository.exists(accountId.value())) {
      return;
    }
    var account = found.orElseThrow(() -> new AccountNotFoundException(accountId));
    account.rollback(transaction);
    accountRepository.save(account);
  }
}
