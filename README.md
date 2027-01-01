# Invoice Desk: back end

Takes a vendor invoice as a PDF, checks it against purchase orders, and gives a decision with its reasons: **approved**, **needs review**, or **rejected**. Every step is visible while it runs and kept afterwards.

**Live demo:** <https://3-6-201-22.sslip.io>. Anyone can look; processing an invoice needs an access code.

This repository holds the process, the API and the database. The screens are in [Zamp_demo_frontend](https://github.com/satsen793/Zamp_demo_frontend).

```mermaid
flowchart LR
    PDF[Invoice PDF] --> Read[Read it<br/>AI or patterns]
    Read --> Check[Check it<br/>plain Java rules]
    Check --> OK([Approved])
    Check --> Person([Needs review])
    Check --> No([Rejected])
    Person --> Human[A person decides,<br/>with a reason]
```

**The main idea:** AI reads, rules decide. The model copies what is printed on the page. Ordinary Java code makes every decision, so each one can be traced to a sentence.

## Run it

| You have | Do this | You get |
|---|---|---|
| Java 21 and Maven | `mvn spring-boot:run` | The API on port 8080 with an in-memory database |
| Docker | Clone both repositories side by side, copy `.env.example` to `.env`, set `DB_PASSWORD`, then `docker compose up -d --build` | The whole app on port 80 with MySQL |

Scans need [Tesseract](https://github.com/tesseract-ocr/tesseract) when no AI key is set. The Docker image already includes it.

## Test it

```bash
mvn test                                        # 102 unit and API tests
scripts/scenarios.sh http://localhost:8080      # 23 scenarios with curl against a running server
```

## Read about it

Start at [docs/README.md](docs/README.md). The reasons behind each choice are in the [decision log](docs/decisions/README.md).
