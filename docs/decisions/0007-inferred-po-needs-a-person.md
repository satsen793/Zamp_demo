# 7. A guessed PO is never approved automatically

**Date:** 1 January 2027 · **Status:** accepted

## Situation
When no PO is named, the process can often work out the right one, sometimes with a score of 100.

## Decision
It suggests the PO and sends the invoice to a person to confirm.

## Why
- The cost of being wrong is not equal. A confirmation takes seconds; a payment against the wrong order takes days to undo and hides who spent what.
- The search is the slow part, and that is still automated.
- A missing PO is itself a signal. Many companies require one, and the vendor should be told.

## Alternatives
- **Approve above a high score:** reasonable later, once confirmations show how often the guess is right. That data is being collected, because the suggestion and the person's choice are both kept.
- **No guess:** simplest, and leaves the slowest work to people.

## Cost
Vendors who never quote a PO always need a person.
