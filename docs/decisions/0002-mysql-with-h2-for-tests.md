# 2. MySQL to run, H2 to test

**Date:** 1 January 2027 · **Status:** accepted

## Situation
MySQL was not installed on the development machine, which raised the question of using H2 everywhere.

## Decision
MySQL 8.4 in Docker for the running app. H2, in memory, for automated tests and a mode that needs only Java. Flyway applies the same schema file to both.

## Why
- The data is relational: vendors, orders, invoices, checks.
- Correctness depends on row locks, isolation levels and a unique key. These have to be real in the running app.
- Docker removes the installation, and H2 keeps the tests quick.

## Alternatives
- **H2 everywhere:** simplest, but it is meant for development, and "how do you stop two invoices overspending one order?" would have a weaker answer.
- **PostgreSQL:** equally suitable. MySQL was already familiar.
- **A document database:** totals and uniqueness across records would move into application code.

## Cost
Two databases can behave differently. The curl scenarios run on MySQL to catch that.
