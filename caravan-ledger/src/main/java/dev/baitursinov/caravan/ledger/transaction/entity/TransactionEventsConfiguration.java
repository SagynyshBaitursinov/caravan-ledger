package dev.baitursinov.caravan.ledger.transaction.entity;

import dev.baitursinov.caravan.event.EntityEventsRegistration;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionAbortionDetails;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionCompletionDetails;
import dev.baitursinov.caravan.ledger.transaction.value.TransactionDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class TransactionEventsConfiguration {

  static final String STARTED = "started";
  static final String COMPLETED = "completed";
  static final String ABORTED = "aborted";

  @Bean
  public EntityEventsRegistration transactionEventsRegistration() {
    return new EntityEventsRegistration(
        Transaction.ENTITY_NAME,
        Map.of(
            STARTED, TransactionDefinition.class,
            ABORTED, TransactionAbortionDetails.class,
            COMPLETED, TransactionCompletionDetails.class));
  }
}
