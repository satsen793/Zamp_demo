# 7. Data model

The schema is in `src/main/resources/db/migration/V1__schema.sql`. Flyway applies it on startup.

```mermaid
erDiagram
    vendor ||--o{ purchase_order : "is given"
    purchase_order ||--|{ purchase_order_line : "lists"
    vendor ||--o{ posted_invoice : "has billed"
    purchase_order ||--o{ posted_invoice : "is used up by"
    invoice_run ||--|| run_document : "was given"
    invoice_run ||--|{ run_stage : "went through"
    invoice_run ||--o{ run_check : "answered"
    invoice_run ||--|{ audit_event : "recorded"
    invoice_run |o--o| posted_invoice : "may post"

    vendor {
        bigint id PK
        varchar tax_id UK
        varchar name
        varchar bank_account
        varchar status
    }
    purchase_order {
        bigint id PK
        varchar po_number UK
        bigint vendor_id FK
        decimal amount "before tax"
        varchar currency
        varchar status
    }
    purchase_order_line {
        bigint purchase_order_id PK
        int line_no PK
        decimal quantity
        decimal unit_price
    }
    invoice_run {
        bigint id PK
        varchar status
        varchar auto_decision
        varchar summary
        text extracted_json
        varchar reviewed_by
        varchar review_note
    }
    run_document {
        bigint run_id PK
        longblob content
    }
    run_stage {
        bigint id PK
        int seq
        varchar status
        bigint duration_ms
    }
    run_check {
        bigint id PK
        varchar code
        varchar outcome
        varchar message
        varchar expected_value
        varchar actual_value
    }
    posted_invoice {
        bigint id PK
        bigint vendor_id FK
        varchar number_key "unique per vendor"
        decimal net_amount
        varchar service_period
        varchar file_hash
    }
    audit_event {
        bigint id PK
        varchar actor
        varchar action
        varchar detail
    }
```

## Two halves

- **The attempt:** `invoice_run` and its children describe what happened when a file was processed. Failures and rejections belong here.
- **The ledger:** `posted_invoice` holds only approved invoices. Balances and duplicate checks read only this table, so a failed attempt can never affect money.

## Choices worth explaining

**The PO balance is not stored.** It is the order amount minus the sum of posted invoices. A stored balance can drift from the invoices behind it, and then nobody knows which is right. The sum is over few rows, so it is cheap.

**`auto_decision` and `status` are separate.** When a person overrides the process, both facts remain. That answers "how often do people disagree with it?", which is the best guide for tuning a rule.

**`number_key` is unique per vendor.** Even if every check above it had a bug, the database itself refuses to record the same invoice twice.

**The PDF has its own table**, so listing runs never loads megabytes of files. In a larger system the files would move to object storage such as S3, and the table would hold the address.

**What was read is kept as JSON**, because it is a snapshot of a document and is always read whole. The few fields that are searched (vendor, number, PO, total) are also columns.

**Money is `decimal(15,2)`** in the database and `BigDecimal` in Java. Times are UTC in the database and local in the browser.
