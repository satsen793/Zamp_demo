# 6. The worst check decides

**Date:** 1 January 2027 · **Status:** accepted

## Situation
Eleven checks have to become one decision.

## Decision
Checks are ordered pass, note, review, reject. The worst one is the decision. All checks run, even after a failure.

## Why
- A serious problem cannot be averaged away by many small successes.
- The reason is always a specific check.
- Running them all means a reviewer sees every problem at once.

## Alternatives
- **A weighted score:** needs weights nobody can justify, and "73 out of 100" is not a reason.
- **Stop at the first failure:** slightly faster, but the reviewer finds the problems one at a time.

## Cost
One strict rule can send many invoices to review. The dashboard counts reasons, so such a rule is easy to find.
