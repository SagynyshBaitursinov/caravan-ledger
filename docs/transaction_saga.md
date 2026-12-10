# Transaction Saga

`Transaction` is an event-sourced entity and a choreography saga over sub-ledger `Account`s.
No orchestrator, no lock, no write spanning several entities.

## Events

```
started ─► completed
        └─► aborted
```

- `started`: carries the `TransactionDefinition` (`startTimestamp`, `legs`).
- `completed`: every debit balance is reserved on corresponding accounts, unless `overdraftAllowed`.
- `aborted`: some `Account` is missing, has another currency, or rejected its debit reservation. Carries the `reason`.
- `completed` and `aborted` are terminal and mutually exclusive. Optimistic concurrency on the entity lets exactly one win.

## Definition

- A `Transaction` is a set of `TransactionLeg`s: `accountId`, `direction` (`DEBIT` / `CREDIT`), `amount`.
- Validated at `start`, before any event:
    - at least one leg;
    - one leg per `Account`;
    - one currency;
    - credits and debits sum up to zero;

## Flow

| Event       | Handler                       | Step                                                                                                                                   |
|-------------|-------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| `started`   | `TransactionStartedHandler`   | Clearing: validate every `Account`, `reserve` every debit balance unless `overdraftAllowed`, then `complete`. Any rejection → `abort`. |
| `completed` | `TransactionCompletedHandler` | Settlement: `settle` every leg.                                                                                                        |
| `aborted`   | `TransactionAbortedHandler`   | Clearing: `rollback` every debit, reserved or not, except on a missing `Account`.                                                      |

- Each step writes to one entity at a time.
- Each step reloads the `Transaction` and acts on its current state, not on the event payload.

## Guarantees

- Events are delivered at least once, in any order.
- Every handler is idempotent and safe to retry.
- When a late `reserve` is requested on an `Account`, and if `Account` is aware that transaction is rolled back,
  `reserve` won't succeed.
- Between `started` and `settle` of the last leg, debited funds are visible as reserved unless `overdraftAllowed`, never disappeared from DB.
