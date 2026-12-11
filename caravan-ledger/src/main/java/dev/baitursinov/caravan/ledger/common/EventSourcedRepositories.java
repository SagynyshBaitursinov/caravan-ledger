package dev.baitursinov.caravan.ledger.common;

import dev.baitursinov.caravan.event.producer.DuplicateEventProductionException;
import dev.baitursinov.caravan.event.sourcing.EventSourcedEntity;
import dev.baitursinov.caravan.event.sourcing.EventSourcedRepository;
import dev.baitursinov.caravan.event.sourcing.EventSourcedRepositoryException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.util.Optional;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class EventSourcedRepositories {

  public static <T extends EventSourcedEntity> Optional<T> find(
      EventSourcedRepository<T> repository, String entityId) {

    var found = repository.findBy(entityId);
    // repository.exists is read-consistent, in case found is empty due to eventual consistency
    if (found.isEmpty() && repository.exists(entityId)) {
      throw new EntityNotYetVisibleException(repository.entityName(), entityId);
    }
    return found;
  }

  public static boolean isConcurrentModification(Throwable throwable) {
    return throwable instanceof EventSourcedRepositoryException
        && throwable.getCause() instanceof DuplicateEventProductionException;
  }
}
