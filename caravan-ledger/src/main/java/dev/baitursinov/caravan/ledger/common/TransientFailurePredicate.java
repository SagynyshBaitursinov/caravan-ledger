package dev.baitursinov.caravan.ledger.common;

import org.springframework.resilience.retry.MethodRetryPredicate;

import java.lang.reflect.Method;

import static dev.baitursinov.caravan.ledger.common.EventSourcedRepositories.isConcurrentModification;

public class TransientFailurePredicate implements MethodRetryPredicate {

  @Override
  public boolean shouldRetry(Method method, Throwable throwable) {
    return isConcurrentModification(throwable)
        || throwable instanceof EntityNotYetVisibleException;
  }
}
