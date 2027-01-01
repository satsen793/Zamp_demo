# 12. Deployment

**Status: live since 1 January 2027 at <https://3-6-201-22.sslip.io>**, on AWS in Mumbai (`ap-south-1`). AI reading is on, with [pattern reading and OCR](decisions/0005-fallback-reader.md) as the fallback.

```mermaid
flowchart TB
    U[Internet] -->|80, 443| SG{Security group}
    Me[Your IP only] -->|22| SG
    SG --> C
    subgraph EC2[EC2, Ubuntu 24.04]
        C[Caddy] --> S[Spring Boot]
        S --> M[(MySQL)]
        M --- V1[(mysql-data)]
        C --- V2[(caddy-data: certificates)]
    end
    S -->|443| G[Model host]
```

## The server

| Setting | Value | Why |
|---|---|---|
| Type | `t3.small`, 2 GB | The containers use about 0.7 GB together when idle. 1 GB would be too tight |
| Disk | 20 GB `gp3` | Images, build cache and data |
| System | Ubuntu Server 24.04 LTS | |
| Open ports | 80 and 443 to everyone, 22 to your IP only | MySQL and the API are never exposed |
| CPU credits | Standard | Heavy use slows down instead of using extra credit |
| Address | One Elastic IP | The link and its certificate survive a stop and start |

The reasons for these settings are in [decision 16](decisions/0016-server-settings.md).

## Keeping it free

The rule is that hosting must never lead to a bill ([decision 15](decisions/0015-free-plan-only.md)). AWS's **Free account plan** is what guarantees it: AWS states that it [incurs no charges](https://docs.aws.amazon.com/awsaccountbilling/latest/aboutv2/free-tier-plans.html). Usage is taken from the sign-up credit, and when the credit or the six months run out the account closes instead of billing.

```mermaid
flowchart TD
    A{Which account plan?} -->|Free| B[Create one server]
    A -->|Paid or unclear| X[Stop. Create nothing]
    B --> C[Usage is taken from credit]
    C --> D{Credit or six months used up?}
    D -->|No| C
    D -->|Yes| E[Account closes, no bill]
    C --> F[Demo finished: delete everything]
```

| Before creating anything | While it exists | Afterwards |
|---|---|---|
| Confirm that the billing page says Free plan and shows credit left | Never choose "Upgrade plan": it [cannot be reversed](https://docs.aws.amazon.com/accounts/latest/reference/upgrade-account.html) | Terminate the instance |
| Set T3 CPU credits to **Standard**, not Unlimited, so that heavy CPU use slows down instead of using extra credit | Do not join AWS Organizations or set up Control Tower: both upgrade the plan automatically | Release the Elastic IP |
| Create one instance, one disk and one address, nothing else | Look at the remaining credit | Check that no disk or snapshot is left |

What it uses, at Mumbai list prices on 1 January 2027, running all the time (730 hours a month):

| Item | Price | A month |
|---|---|---|
| `t3.small` | $0.0224 an hour | $16.35 |
| Public IPv4 address | $0.005 an hour | $3.65 |
| 20 GB `gp3` disk | $0.0912 per GB-month | $1.82 |
| **Total** | | **about $21.80** |

The $100 sign-up credit therefore lasts about four and a half months, until around the middle of May 2027. That is before the plan itself ends on 1 July. Stopping the server when nobody needs it makes the credit last longer, but the address and the disk are still counted.

AWS lists `t3.small` as [free tier eligible](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/ec2-free-tier-usage.html).

## First installation

On the server:

```bash
curl -fsSL https://raw.githubusercontent.com/satsen793/Zamp_demo/main/deploy/setup.sh -o setup.sh
less setup.sh        # read it first
bash setup.sh
```

The script adds swap space (the build needs more memory than the app), installs Docker, clones both repositories, creates `.env` with a random database password and access code, and starts everything. It can be run again safely.

Log out and in once, so that `docker` works without `sudo`. Then add the AI key on the server, never in the repository:

```bash
nano ~/invoice-desk/Zamp_demo/.env     # set AI_API_KEY=
cd ~/invoice-desk/Zamp_demo && docker compose up -d
```

## HTTPS

Caddy gets a certificate by itself when it has a host name. Without a domain, `sslip.io` gives one that points at the IP: for `3.15.20.7` it is `3-15-20-7.sslip.io`. The setup script fills this in. Attach an Elastic IP first, because a normal public IP changes when the instance is stopped.

## Operating it

| Task | Command, in `~/invoice-desk/Zamp_demo` |
|---|---|
| Status | `sudo docker compose ps` |
| Logs | `docker compose logs -f backend` |
| Update | `bash deploy/setup.sh` |
| Check everything (deletes all runs) | `ACCESS_CODE=... scripts/scenarios.sh https://your-address` |
| Back up | `docker compose exec mysql sh -c 'mysqldump --no-tablespaces -uinvoicedesk -p$MYSQL_PASSWORD invoicedesk' > backup.sql` |
| Stop | `docker compose down` (data is kept; adding `-v` deletes it) |

Containers restart by themselves after a crash or a reboot. On `docker compose up`, each waits until the one it needs is healthy. After a reboot Docker starts them all at once, so for about two minutes the page opens but shows errors until the API is ready.

If SSH stops answering, your own IP has probably changed. Update the port 22 rule in the security group to the new one.

## What was checked on the live server

On 1 January 2027, before AI reading was turned on ([results with the live model](11-testing.md#the-live-model)):

| Check | Result |
|---|---|
| The 23 curl scenarios, sent to the public HTTPS address from the server itself | 23 passed, in 46 seconds |
| Page, API and certificate from another network | Working. HTTP redirects to HTTPS |
| A change without the access code | Refused with 401 |
| Ports 3306 and 8080 from outside | Closed |
| Reboot of the whole server | Everything came back by itself in about two minutes, with the data kept |
| Scan read with OCR | About 6 seconds of work |
| Memory in use after the scenarios | 1.3 GB of 1.9 GB |
| First installation, including both builds | About 9 minutes |

## Settings

| Variable | Default | Purpose |
|---|---|---|
| `DB_PASSWORD` | none, required | MySQL password |
| `APP_ACCESS_CODE` | empty: open | Code for processing and reviewing |
| `AI_API_KEY` | empty: AI off | Model host key |
| `AI_BASE_URL`, `AI_MODEL` | Groq, `qwen/qwen3.8-27b` | Any host with an OpenAI-style API |
| `AI_RESPONSE_FORMAT` | `json_schema` | `json_object` for hosts without schema support |
| `AI_REASONING_EFFORT` | `none` | Empty for hosts that refuse this setting |
| `SITE_ADDRESS` | `:80` | A host name turns on HTTPS |
