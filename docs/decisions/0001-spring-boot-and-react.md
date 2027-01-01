# 1. Spring Boot and React with Redux

**Date:** 1 January 2027 · **Status:** accepted

## Situation
The brief allows any stack, including no-code tools. It asks for a process that runs live, a clear interface, and choices that can be explained.

## Decision
Java 21 with Spring Boot for the process and API. React with Redux Toolkit for the screens.

## Why
- The hard part is rules, money and transactions, where Java and Spring are strong: exact decimals, types and declarative transactions.
- Every choice has to be explained live, and a known stack can be explained in depth.
- The live view receives a stream of states from outside the page. A store with one way to change it suits that.

## Alternatives
- **n8n, Zapier or Make:** faster to start. But duplicate logic, row locks and testing do not fit in boxes and arrows.
- **Python:** better AI libraries, but AI is one step in eight here, and it is a single HTTP call.
- **React without Redux:** enough for this size. Redux was kept because the live state, filters and shared reference data benefit from one place.

## Cost
More setup than a script, and a server that needs about half a gigabyte of memory.
