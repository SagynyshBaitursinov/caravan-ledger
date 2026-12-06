package dev.baitursinov.caravan.ledger.transaction.service.settlement;

import dev.baitursinov.caravan.ledger.transaction.entity.Transaction;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionId;
import dev.baitursinov.caravan.event.Event;
import dev.baitursinov.caravan.event.EventType;
import dev.baitursinov.caravan.event.NoPayload;
import dev.baitursinov.caravan.event.consumer.handler.EventHandler;
import org.springframework.stereotype.Component;

import static dev.baitursinov.caravan.ledger.transaction.entity.TransactionEventsConfiguration.COMPLETED;

@Component
public class TransactionCompletedHandler implements EventHandler<NoPayload> {

  private static final EventType INTERESTED_EVENT_TYPE = new EventType(Transaction.ENTITY_NAME, COMPLETED);

  private final TransactionSettlementService transactionSettlementService;

  public TransactionCompletedHandler(TransactionSettlementService transactionSettlementService) {
    this.transactionSettlementService = transactionSettlementService;
  }

  @Override
  public String group() {
    return "settlement";
  }

  @Override
  public boolean isOfInterest(Event<NoPayload> event) {
    return INTERESTED_EVENT_TYPE.equals(event.eventType());
  }

  @Override
  public void handle(Event<NoPayload> event) {
    transactionSettlementService.settle(TransactionId.of(event.entityReference().entityId()));
  }
}
