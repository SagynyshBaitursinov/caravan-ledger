package dev.baitursinov.caravan.ledger.account.service;

import dev.baitursinov.caravan.ledger.account.entity.Account;
import dev.baitursinov.caravan.ledger.account.entity.AccountRepository;
import dev.baitursinov.caravan.ledger.account.exception.AccountNotFoundException;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.account.value.AccountOpeningDetails;
import dev.baitursinov.caravan.ledger.common.RetryOnTransientFailure;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.joda.money.CurrencyUnit;
import org.springframework.stereotype.Service;

import java.util.Optional;

import static dev.baitursinov.caravan.ledger.common.EventSourcedRepositories.find;

@Service
@RequiredArgsConstructor
public class AccountService {

  private final AccountRepository accountRepository;

  @RetryOnTransientFailure
  public Account get(AccountId accountId) {
    return find(accountRepository, accountId.value())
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

  @RetryOnTransientFailure
  public boolean reserveBalance(AccountId accountId, Transaction transaction) {
    var account = get(accountId);
    account.reserve(transaction);
    accountRepository.save(account);
    return account.hasReservedTransaction(transaction.id());
  }

  @RetryOnTransientFailure
  public void settle(AccountId accountId, Transaction transaction) {
    var account = get(accountId);
    account.settle(transaction);
    accountRepository.save(account);
  }

  @RetryOnTransientFailure
  public void rollback(AccountId accountId, Transaction transaction) {
    find(accountRepository, accountId.value()).ifPresent(account -> {
      account.rollback(transaction);
      accountRepository.save(account);
    });
  }
}
