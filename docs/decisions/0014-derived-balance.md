# 14. Work out the order balance, do not store it

**Date:** 1 January 2027 · **Status:** accepted

## Situation
Every invoice needs to know what is left on its order.

## Decision
What is left = order amount − sum of posted invoices, worked out each time.

## Why
- One source of truth. A stored balance can disagree with the invoices behind it.
- The history explains the number, and the orders page shows exactly that.

## Alternatives
- **A `remaining` column:** faster to read, but every correction has to update two places.

## Cost
A sum on each read. With an index and a few invoices for each order, that is negligible. At a very large scale, a checked running total could be added.
