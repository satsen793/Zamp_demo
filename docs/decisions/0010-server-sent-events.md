# 10. Server-Sent Events for the live view

**Date:** 1 January 2027 · **Status:** accepted

## Situation
The screen must show each stage as it happens.

## Decision
The server pushes the whole run over Server-Sent Events after each change. If the stream is lost for good, the page asks every two seconds instead.

## Why
- Updates flow one way, from server to browser.
- It is plain HTTP, needs no library, and browsers reconnect by themselves.
- Sending the whole state means a missed event does no harm.

## Alternatives
- **WebSockets:** two-way, which is not needed, with more to configure in the proxy.
- **Polling only:** simplest, but it is either late or wasteful.

## Cost
Each viewer holds a connection open, for two minutes at most. The proxy must not compress or buffer the stream, and its configuration says so.
