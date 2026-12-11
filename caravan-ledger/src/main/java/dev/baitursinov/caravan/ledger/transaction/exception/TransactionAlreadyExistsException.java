package dev.baitursinov.caravan.ledger.transaction.exception;

import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;

public class TransactionAlreadyExistsException extends RuntimeException {

  public TransactionAlreadyExistsException(TransactionId transactionId) {
    super("transactionId=%s already exists with different legs".formatted(transactionId));
  }
}
