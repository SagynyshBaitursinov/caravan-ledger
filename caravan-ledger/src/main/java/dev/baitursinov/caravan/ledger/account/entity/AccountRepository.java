package dev.baitursinov.caravan.ledger.account.entity;

import dev.baitursinov.caravan.entity.EntityReference;
import dev.baitursinov.caravan.event.sourcing.EventSourcedRepository;
import dev.baitursinov.caravan.event.sourcing.EventSourcingRepositoryContext;
import dev.baitursinov.caravan.event.sourcing.EventStore;
import dev.baitursinov.caravan.ledger.account.value.AccountId;
import dev.baitursinov.caravan.ledger.account.value.AccountOpeningDetails;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class AccountRepository extends EventSourcedRepository<Account> {

  private final EventStore eventStore;

  public AccountRepository(EventSourcingRepositoryContext context,
                           EventStore eventStore) {
    super(Account.class, context);
    this.eventStore = eventStore;
  }

  public Optional<AccountOpeningDetails> findOpeningDetails(AccountId accountId) {
    return eventStore
        .findSequencedEvent(new EntityReference(entityName(), accountId.value()), 1L)
        .map(opened -> (AccountOpeningDetails) opened.payload());
  }

  @Override
  protected Account createWithBlankState(String entityId) {
    return new Account(AccountId.of(entityId));
  }
}
