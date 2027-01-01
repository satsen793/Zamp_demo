# 8. Concurrency and consistency

## The problem

An order has 7,500 left. Two invoices for 5,000 arrive together. Each run looks at the balance, sees 7,500, and decides it fits. Both are approved, and the order is 2,500 over. Neither run made a mistake. This is the classic check-then-act race.

## The solution

The checks in stages 6 and 7 are for the person watching. The ones that count run again in stage 8, inside one transaction that holds a lock on the vendor's row.

```mermaid
sequenceDiagram
    participant A as Invoice A, 5,000
    participant V as Vendor row
    participant L as Ledger
    participant B as Invoice B, 5,000
    A->>V: SELECT ... FOR UPDATE
    Note over A,V: A holds the lock
    B->>V: SELECT ... FOR UPDATE
    Note over B,V: B waits
    A->>L: what is left? 7,500
    A->>L: post 5,000
    A->>V: commit, lock released
    Note over B,V: B holds the lock
    B->>L: what is left? 2,500
    B->>B: does not fit, needs review
    B->>V: commit
```

If the second look finds something the first did not, the new check is saved under the "Decide" stage, so the change of mind is visible.

### Why lock the vendor and not the order

Duplicates are searched across all of a vendor's invoices, which may be on different orders. Locking an order would not stop the same invoice landing on two of them. Everything that can conflict belongs to one vendor, and different vendors never wait for each other.

### Why not optimistic locking

Optimistic locking detects a conflict afterwards and retries. Here the conflicting change is a **new row** in the ledger, not a changed version of an existing one, so there is no version number to compare. The lock is held for a few milliseconds, so waiting is cheaper than retrying.

## The isolation level matters

MySQL's default is `REPEATABLE READ`. A transaction sees the data as it was at its first ordinary read, even after it has waited for a lock. In the review flow the run is read before the vendor lock is taken, so a transaction could hold the lock and still look at an old ledger.

Both deciding transactions therefore use `READ COMMITTED`: each query sees everything committed so far, including what the previous lock holder just wrote.

## Two people reviewing at once

A review first locks the run itself. The second person's request waits, then finds the run already settled and gets `409 Conflict`. The same applies to a double click.

Time also passes between a run and its review. On approval, the duplicate and balance checks run again. If there is a problem the reviewer was **not** shown, the request is refused with that problem, and they must choose "Approve anyway". An exact duplicate cannot be forced through at all.

## Layers

```mermaid
flowchart TB
    a[Stage checks: fast, visible, can be out of date] --> b[Checks again under the vendor lock: correct]
    b --> c[Unique key on vendor and number: the last line of defence]
```

## Evidence

- An automated test starts four copies of one invoice at the same time and requires exactly one approval.
- The same was run three times against real MySQL: each time one approved and three rejected.
- Three simultaneous approvals of one review gave one `200` and two `409`.

## Retries of an upload

Uploading the same file twice creates two runs, which is right because two attempts happened. The second is rejected by its file hash once the first is approved, so the ledger stays correct.
