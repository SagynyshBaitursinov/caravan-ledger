# Sub-ledger Account

`Account` is an event-sourced entity.

## Events

```
opened ─► balance-reserved ─► transaction-settled
      │                   └─► transaction-rolled-back
      ├─► reservation-rejected
      ├─► transaction-rolled-back (even if not reserved, to prevent reservation due to duplicate processing)
      └─► transaction-settled (without reservation for credit, or debit if overdraftAllowed)
```

- `opened`: fixes `currency` and possibility of overdrafts (`overdraftAllowed`).
- `balance-reserved`: reserves the amount of one `DEBIT` `TransactionLeg`.
- `reservation-rejected`: rejects one `DEBIT` `TransactionLeg` above `availableBalance`. Carries the `reason`.
- `transaction-settled`: records `SettlementDetails` of one `TransactionLeg` into `balance`, releasing the reservation
  of a `DEBIT`.
- `transaction-rolled-back`: rolls back one `DEBIT` `TransactionLeg`, releasing its reservation if any.

## Balances

- `balance`: sum of settled legs.
- `reservedBalance`: sum of reserved `DEBIT` amounts.
- `availableBalance = balance − reservedBalance`.
- Reserved funds are not spendable to prevent double spending in case of transaction abortion.

## Rules

- One settlement per `Transaction` per `Account`.
- `clear` and `settle` reject a leg in another currency (`CurrencyMismatchException`).
- `clear` rejects a `DEBIT` above `availableBalance` (`reservation-rejected`).
- `clear` records nothing if `overdraftAllowed`.
- `clear` accepts a `DEBIT` only.
- `rollback` accepts a `DEBIT` only.
- `rollback` of a rejected `DEBIT` records nothing.
- `rollback` records nothing if `overdraftAllowed`.
- `settle` of a `DEBIT` requires a reservation unless `overdraftAllowed`.
- `settle` and `rollback` are mutually exclusive per `Transaction`.

## Guarantees

Commands arrive at least once, in any order.

- One `Account` cannot be modified in parallel due to the framework constraints. No lost updates are possible.
- Changes happening to single Account and events published on those are single unit of consistency.
- `clear`, `settle`, `rollback` are idempotent per `TransactionId`.
- `balanceReservations`, `rejectedTransactions`, `settledTransactions` and `rolledBackTransactions` are the dedup
  markers.
- A rejection is saved like a reservation, so a rejection decided on a stale `Account` fails to be saved and is
  decided again.
- `rollback` is accepted before `clear`. The marker makes a late `clear` a no-op, so funds of an aborted
  `Transaction` are never reserved.

## Boundaries

- `Account` knows only its own leg. It never reads other accounts.
- `Account` does not decide the outcome of a `Transaction`. It only accepts or rejects its leg.
- `Account` entities can be stored in different data stores enabling horizontal scaling as per events-caravan framework.