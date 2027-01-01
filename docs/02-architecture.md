# 2. Architecture

## In context

```mermaid
flowchart LR
    Clerk((Clerk)) -->|uploads, reviews| App[Invoice Desk]
    Manager((Manager)) -->|dashboard| App
    App -->|invoice text or page image| AI[Open model host<br/>Qwen, OpenAI-style API]
    App -.->|not built: payment| ERP[ERP or bank]
```

Only the reading step depends on anything outside. If the model host is down, the app falls back and keeps working ([chapter 4](04-reading-invoices.md)).

## The running parts

```mermaid
flowchart TB
    Browser[Browser<br/>React + Redux]
    subgraph EC2[One EC2 server, Docker Compose]
        Caddy[frontend container<br/>Caddy: static files, HTTPS, proxy]
        Spring[backend container<br/>Spring Boot 4, Java 21, Tesseract]
        DB[(mysql container<br/>MySQL 8.4)]
    end
    Groq[Model host]
    Browser -->|HTTPS| Caddy
    Caddy -->|"/api/*"| Spring
    Spring -->|JDBC| DB
    Spring -->|HTTPS, optional| Groq
    DB --- Vol[(volume)]
```

Only Caddy is reachable from outside. The API and the database have no published ports.

Because the page and the API share one address, there is no cross-origin setup to get wrong, and the same front end build works in every environment.

## Inside the back end

```mermaid
flowchart TB
    web[web<br/>controllers, DTOs, errors, access code]
    pipeline[pipeline<br/>stages, live events, review, transactions]
    extract[extract<br/>PDF, AI reader, pattern reader, OCR]
    rules[rules<br/>checks and decision]
    domain[domain<br/>entities and repositories]
    demo[demo<br/>sample invoices and seed data]
    web --> pipeline
    web --> demo
    pipeline --> extract
    pipeline --> rules
    pipeline --> domain
    rules --> domain
    rules --> extract
```

| Package | Job | Knows nothing about |
|---|---|---|
| `extract` | Turn a PDF into an `ExtractedInvoice` | Vendors, orders, decisions |
| `rules` | Turn an `ExtractedInvoice` plus reference data into `Check`s and a `Decision` | HTTP, the database, AI |
| `pipeline` | Run the stages in order, save and announce each one | How a rule works |
| `domain` | Store things | Everything else |
| `web` | Speak HTTP | How a decision is made |

The rules receive plain objects and return plain objects. That is why a rule can be tested in a millisecond without Spring, a database or a PDF.

## One invoice, end to end

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant C as RunController
    participant P as RunPipeline
    participant S as RunStore
    participant D as MySQL
    participant E as RunEvents
    B->>C: POST /api/runs (PDF)
    C->>P: submit(name, bytes)
    P->>S: create run, document, 8 pending stages
    S->>D: one transaction
    P-->>C: run id, work queued
    C-->>B: 202 Accepted, id
    B->>E: GET /api/runs/{id}/events
    E-->>B: current state
    loop each stage, on a worker thread
        P->>S: stage is running
        S->>D: commit
        P->>E: publish
        E-->>B: whole run
        P->>P: do the work
        P->>S: result and checks
        S->>D: commit
        P->>E: publish
        E-->>B: whole run
    end
    P->>S: decide
    S->>D: lock vendor, check again, post, commit
    P->>E: publish, then close the stream
    E-->>B: final state
```

**Why 202 and not 200.** Reading a scan can take seconds. Holding the upload request open would tie the result to one browser connection. Instead the run exists from the first moment, survives a closed tab, and can be watched by several people.

## Live updates

The server pushes with Server-Sent Events (SSE). Traffic goes only one way, which is all SSE does, and it is ordinary HTTP, so it passes through the proxy and the browser reconnects by itself.

Each event carries the **whole run**, not just the change. That costs a few kilobytes and removes a class of bugs: a viewer who joins late, or misses an event, is corrected by the next one. The publish method is synchronized, so an older state can never overtake a newer one.

## Threads

| Work | Where it runs |
|---|---|
| HTTP requests | Tomcat's threads, for milliseconds |
| Pipeline runs | A pool of 4 threads with a queue of 50 |
| A full queue | The run is marked as failed and the caller gets 503, so nothing waits silently |

On shutdown the server gives running invoices 20 seconds to finish. On startup, any run still marked as running was cut off, so it is closed as failed with an explanation.

## Technology

| Choice | Version | Reason | Decision |
|---|---|---|---|
| Java and Spring Boot | 21, 4.1 | Rules-heavy work, strong transactions, well known to the author | [1](decisions/0001-spring-boot-and-react.md) |
| MySQL | 8.4 | Relational data, row locks, unique keys | [2](decisions/0002-mysql-with-h2-for-tests.md) |
| Flyway | managed by Spring | The schema is versioned and reviewed like code | [2](decisions/0002-mysql-with-h2-for-tests.md) |
| PDFBox and Tesseract | 3.0, 5 | Read text layers, render pages, read scans without AI | [5](decisions/0005-fallback-reader.md) |
| Qwen through an OpenAI-style API | qwen3.8-27b | An open model that reads text and images; the host can be swapped | [4](decisions/0004-open-model-behind-a-standard-api.md) |
| React, Redux Toolkit, Vite | 19, 2, 8 | One predictable place for live state | [1](decisions/0001-spring-boot-and-react.md) |
| Caddy | 2 | Static files, proxy and automatic HTTPS in a few lines | [12](decisions/0012-one-server-with-docker-compose.md) |
