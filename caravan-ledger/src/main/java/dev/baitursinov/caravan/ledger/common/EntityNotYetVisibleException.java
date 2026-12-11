package dev.baitursinov.caravan.ledger.common;

public class EntityNotYetVisibleException extends RuntimeException {

  public EntityNotYetVisibleException(String entityName, String entityId) {
    super(
        "%s=%s exists, but could not be loaded yet due to eventual consistency"
            .formatted(entityName, entityId));
  }
}
