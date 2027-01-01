# 13. Limits and next steps

## What this version does not do

| Limit | Effect | What would change it |
|---|---|---|
| No email intake | Invoices are uploaded by hand | A mailbox listener that calls the same `submit` method |
| No goods receipt | It compares the invoice with the order, not with what was delivered (two-way, not three-way matching) | A receipts table and one more rule |
| One invoice per PDF | A file with several invoices is read as one | A splitting step before reading |
| No credit notes | Negative totals go to a person | A credit type that gives back order balance |
| One PO per invoice | An invoice across two orders goes to a person | Allocation per line |
| No currency conversion | A mismatch goes to a person | Exchange rates with a date |
| No user accounts | Reviewer names are not proven | Single sign-on and roles |
| Word matching for items | Synonyms are missed | Item codes, or embeddings |

Each gap ends in "a person looks", never in a silent approval.

## If volume grew

```mermaid
flowchart LR
    subgraph Now
        n1[Thread pool] --> n2[(MySQL: data and PDFs)]
    end
    subgraph Later
        l0[Mailbox] --> l1[Queue, such as SQS]
        l1 --> l2[Several workers]
        l2 --> l3[(Managed MySQL)]
        l2 --> l4[(S3 for PDFs)]
    end
    Now ~~~ Later
```

What would need to change, in order:

1. **The queue.** Runs wait in memory now, so a restart loses them (they are marked as failed, not forgotten). A durable queue would resume them.
2. **Live events.** They come from the process that runs the invoice. With several servers they would go through a shared channel such as Redis.
3. **The dashboard.** It counts over all runs in memory. Past some tens of thousands of runs, that should become grouped queries.

The vendor lock already works across several servers, because it lives in the database.

## What to measure first

1. **Share approved without help.** The reason the process exists.
2. **How often people overrule it, by check.** A check that is always overruled is set wrong.
3. **Reading accuracy by vendor and field**, on real invoices with known answers.
