# 9. Lock the vendor while deciding

**Date:** 1 January 2027 · **Status:** accepted

## Situation
Two invoices processed together can each fit an order that cannot hold both.

## Decision
The final stage takes a row lock on the vendor, repeats the duplicate and balance checks, and posts in the same transaction, at `READ COMMITTED`. A unique key on vendor and invoice number backs it up.

## Why
- All possible conflicts are between invoices of one vendor, so this is the smallest lock that covers them all.
- It works with any number of servers, because the database holds it.
- It lasts milliseconds.

## Alternatives
- **One worker thread:** correct on one server only, and every vendor waits for every other.
- **Optimistic locking:** the conflict is a new row, not a changed one, so there is no version to compare.
- **`SERIALIZABLE` isolation:** correct, but brings deadlocks and retries.

## Cost
Invoices from one vendor are decided one at a time. [Chapter 8](../08-concurrency.md) has the details.
