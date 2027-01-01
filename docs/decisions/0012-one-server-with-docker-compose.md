# 12. One server with Docker Compose

**Date:** 1 January 2027 · **Status:** accepted, deployed on 1 January 2027

## Situation
The app needs a public address, at close to no cost, that is simple to start and repair.

## Decision
One EC2 instance running three containers with Docker Compose: Caddy, Spring Boot and MySQL.

## Why
- One command starts the same thing on a laptop and on the server.
- It fits a small instance covered by AWS's sign-up credit.
- Caddy gets HTTPS certificates without extra tools.

## Alternatives
- **RDS for MySQL:** backups and failover, but more cost and setup than a demo needs. Moving later means changing the database address.
- **ECS or Kubernetes:** solves problems of scale that do not exist here.
- **Nginx:** just as capable, but certificates need a second tool.

## Cost
One server is one point of failure, and backups are manual.
