# 12. Deployment

**Status: prepared and tested in containers locally. Not yet on AWS.**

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

AWS lists `t3.small` as [free tier eligible](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/ec2-free-tier-usage.html) for new accounts. It is paid from the sign-up credit, and the free period ends after 6 months or when the credit runs out.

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

Containers restart by themselves after a crash or a reboot. Each waits until the one it needs is healthy, so the page never appears before the API is ready.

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
