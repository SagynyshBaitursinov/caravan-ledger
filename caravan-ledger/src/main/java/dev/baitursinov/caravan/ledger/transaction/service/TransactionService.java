package dev.baitursinov.caravan.ledger.transaction.service;

import dev.baitursinov.caravan.ledger.common.RetryOnTransientFailure;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.entity.TransactionRepository;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionNotFoundException;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.ZonedDateTime;
import java.util.List;

import static dev.baitursinov.caravan.ledger.common.EventSourcedRepositories.find;

@Service
@RequiredArgsConstructor
public class TransactionService {

  private final TransactionRepository transactionRepository;

  @RetryOnTransientFailure
  public Transaction get(TransactionId transactionId) {
    return find(transactionRepository, transactionId.value())
        .orElseThrow(() -> new TransactionNotFoundException(transactionId));
  }

  public Transaction start(List<TransactionLeg> legs) {
    var transaction = Transaction.start(ZonedDateTime.now(), legs);
    transactionRepository.save(transaction);
    return transaction;
  }

  public void complete(Transaction transaction) {
    transaction.complete();
    transactionRepository.save(transaction);
  }

  public void abort(Transaction transaction, String reason) {
    transaction.abort(reason);
    transactionRepository.save(transaction);
  }
}
