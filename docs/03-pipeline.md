# 3. The pipeline

Eight stages run in a fixed order. Code: `pipeline/RunPipeline.java`.

| # | Stage | Question | Can stop approval? |
|---|---|---|---|
| 1 | Receive document | Is this a PDF we can open? | It ends the run if not |
| 2 | Read invoice | What does it say? | It ends the run if nothing can read it |
| 3 | Check completeness | Is anything missing? Does it add up? | Yes |
| 4 | Verify vendor | Do we know them? Is the bank account right? | Yes |
| 5 | Match purchase order | Which order is this for? | Yes |
| 6 | Look for duplicates | Have we approved this already? | Yes |
| 7 | Check amounts | Does it fit the order and its prices? | Yes |
| 8 | Decide | What is the worst thing we found? | It is the decision |

## States

```mermaid
stateDiagram-v2
    direction LR
    [*] --> QUEUED
    QUEUED --> RUNNING
    RUNNING --> APPROVED: all checks pass
    RUNNING --> NEEDS_REVIEW: a check wants a person
    RUNNING --> REJECTED: a check says never
    RUNNING --> FAILED: unreadable or an error
    QUEUED --> FAILED: server busy or restarted
    NEEDS_REVIEW --> APPROVED: person approves
    NEEDS_REVIEW --> REJECTED: person rejects
    APPROVED --> [*]
    REJECTED --> [*]
    FAILED --> [*]
```

`FAILED` and `REJECTED` are different on purpose. Rejected is a judgement about the invoice. Failed means no judgement was made, so the invoice still needs handling.

A stage has its own state: pending, running, passed, flagged, failed or skipped. **Flagged** means the stage did its job and found a problem. **Failed** means it could not do its job.

## Every stage is its own transaction

```mermaid
flowchart LR
    subgraph Early[Stages 1 to 7]
        direction LR
        a[start: commit] --> b[work:<br/>no transaction open] --> c[finish: commit]
    end
    Early --> Last
    subgraph Last[Stage 8: one transaction]
        direction LR
        d[lock vendor] --> e[check duplicates and<br/>balance again] --> f[save decision] --> g[post to ledger]
    end
```

- Committing per stage is what makes the live view real. Another connection can see stage 3 while stage 4 runs.
- No transaction is open during the work itself, so a slow model call never holds a database connection.
- The last stage is different. The decision and the ledger entry must both happen or neither, so they share one transaction.

## When something goes wrong

| Problem | What happens |
|---|---|
| Not a PDF, damaged, locked, or too long | Run fails at stage 1 with that reason; later stages are skipped |
| AI host is down, slow, or answers nonsense | One retry where it makes sense, then the fallback reader; the stage says so |
| Scan with no AI and no OCR installed | Run fails at stage 2 with that reason |
| Unexpected error anywhere | Run fails, the error is logged, nothing is approved |
| Server restarts mid-run | Run is closed as failed on startup |

The direction of failure is always the same: **an error can stop an approval but can never cause one.** Even an empty list of checks produces "needs review", and a test holds it to that.

## The pause between stages

The rules finish in milliseconds, too fast for a person to follow. `STAGE_PAUSE` (500 ms by default) waits before each stage. The timings on screen measure only the work and leave the pause out. Set it to `0ms` for real use.
