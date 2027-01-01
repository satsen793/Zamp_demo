# 16. Settings of the live server

**Date:** 1 January 2027 · **Status:** accepted

## Situation
Decisions [12](0012-one-server-with-docker-compose.md) and [15](0015-free-plan-only.md) say one server, on the Free plan. The server still needed a size, an address and a way in.

## Decision

| Setting | Choice | Reason |
|---|---|---|
| CPU credits | T3 **Standard** | Unlimited, the default for T3, spends extra sign-up credit under load. Standard slows down instead |
| Address | Elastic IP with an `sslip.io` name | HTTPS needs a host name, and a normal public IP changes when the server is stopped. No domain has to be bought |
| Build | On the server, one image at a time, with 2 GB of swap | No image registry to run. Two builds at once would compete for 2 GB of memory |
| SSH | Key only, from one IP address | The smallest opening that still allows maintenance |
| Instance metadata | IMDSv2 only, one network hop | A request forged through the app cannot read it from inside a container |
| AWS permissions | No IAM role on the server | The app calls no AWS service, so a break-in gains no AWS access |
| Disk | 20 GB, encrypted, deleted with the server | Nothing is left behind using credit |

## Alternatives
- **Unlimited CPU credits:** faster builds, at an extra charge against the credit for sustained load.
- **Build elsewhere and pull from a registry:** quicker updates and less load on the server, but another service to set up and secure. Worth it once updates are frequent.
- **Session Manager instead of SSH:** no open port at all, but it needs an IAM role on the server.
- **A purchased domain:** nicer to read, but it costs money.

## Cost
T3 in Standard mode starts with no saved CPU credits, so the first installation took about 9 minutes. An update that rebuilds both images can also be slow. The `sslip.io` name depends on a free outside service: if that is down, the link stops working.
