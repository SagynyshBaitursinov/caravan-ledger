package dev.baitursinov.caravan.ledger.transaction.service;

import dev.baitursinov.caravan.event.sourcing.EventSourcedRepositoryException;
import dev.baitursinov.caravan.ledger.common.RetryOnTransientFailure;
import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.entity.TransactionRepository;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionAlreadyExistsException;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionNotFoundException;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionLeg;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.ZonedDateTime;
import java.util.List;

import static dev.baitursinov.caravan.ledger.common.EventSourcedRepositories.find;
import static dev.baitursinov.caravan.ledger.common.EventSourcedRepositories.isConcurrentModification;

@Service
@RequiredArgsConstructor
public class TransactionService {

  private final TransactionRepository transactionRepository;

  @RetryOnTransientFailure
  public Transaction get(TransactionId transactionId) {
    return find(transactionRepository, transactionId.value())
        .orElseThrow(() -> new TransactionNotFoundException(transactionId));
  }

  @RetryOnTransientFailure
  public Transaction start(TransactionId transactionId, List<TransactionLeg> legs) {
    var transaction = Transaction.start(transactionId, ZonedDateTime.now(), legs);
    try {
      transactionRepository.save(transaction);
      return transaction;
    } catch (EventSourcedRepositoryException exception) {
      if (!isConcurrentModification(exception)) {
        throw exception;
      }
      return existing(transactionId, legs);
    }
  }

  private Transaction existing(TransactionId transactionId, List<TransactionLeg> legs) {
    var existing = find(transactionRepository, transactionId.value())
        .orElseThrow(() -> new IllegalStateException(
            "transactionId=%s is saved but does not exist".formatted(transactionId)));
    if (!existing.legs().equals(legs)) {
      throw new TransactionAlreadyExistsException(transactionId);
    }
    return existing;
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
