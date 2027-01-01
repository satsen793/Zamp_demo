# 5. Decision rules

Each rule returns a **check**: a title, an outcome, a sentence, and, where useful, the expected and actual values. The decision is the worst outcome found.

```mermaid
flowchart LR
    PASS --> NOTE --> REVIEW --> REJECT
    PASS -.-> A([Approved])
    NOTE -.-> A
    REVIEW -.-> B([Needs review])
    REJECT -.-> C([Rejected])
```

There is no overall score. With a score, a wrong bank account could be outweighed by ten things that are fine. With "the worst wins", it cannot, and the explanation is simply the sentence from the check that decided.

## All checks

| Check | Passes when | Otherwise |
|---|---|---|
| Required details | Vendor, number, date, currency and total are present | Review, naming what is missing |
| Arithmetic | Lines, subtotal, tax and total agree within 0.05 | Review |
| Invoice date | Not more than a day ahead, not more than 365 days old | Review |
| AI reading verified | Key values appear in the PDF text | Review |
| Approved vendor | Tax ID matches, or the name is at least 80% alike | Unknown or mismatched: review. Blocked: **reject** |
| Bank details | The account is absent, or equal to the one on file | Review |
| Purchase order | The named PO exists, is open, and belongs to this vendor | Review, with a suggestion if there is one |
| Currency | The invoice and the PO agree | Review |
| Not a duplicate | Nothing in the ledger looks like it | Exact repeat: **reject**. Likely resend: review |
| Order balance | The net amount fits what is left, or is within tolerance | Within tolerance: note. Beyond: review |
| Agreed prices | Unit prices are at most 2% above the PO | Dearer: review. Item not on the order: note |

## Tolerance

Allowed overrun = the **smaller** of 2% of the order and USD 100.

| Order | 2% | Allowed |
|---|---|---|
| 1,000 | 20 | 20 |
| 5,000 | 100 | 100 |
| 30,000 | 600 | **100** |

A percentage alone would wave through 600 on a large order. A fixed amount alone would allow a 10% overrun on a small one. Tolerance exists for rounding and freight, not for negotiation.

Tolerance applies to the order's total, not to each invoice. Otherwise a vendor billing in ten parts could use it ten times.

## Duplicates

```mermaid
flowchart TD
    A[Approved invoices<br/>from this vendor] --> B{Same file?}
    B -- yes --> R([Reject])
    B -- no --> C{Same number?}
    C -- yes --> C2{Same total?}
    C2 -- yes --> R
    C2 -- no --> RV([Review:<br/>maybe a correction])
    C -- no --> D{Same net amount,<br/>within 90 days?}
    D -- no --> P([Pass])
    D -- yes --> E{Service month known<br/>on both?}
    E -- "yes, same month" --> RV2([Review:<br/>looks like a resend])
    E -- "yes, other month" --> P2([Pass:<br/>regular repeat])
    E -- no --> F{Items at least<br/>75% alike?}
    F -- yes --> RV2
    F -- no --> P
```

Invoice numbers are compared after removing punctuation, case and leading zeros, so `INV-0042` and `inv 42` are the same number.

Only approved invoices count. An invoice that is still in review has not been paid, so it cannot be paid twice. It is checked again at the moment someone approves it.

## Finding a PO that is not named

Every open PO of the vendor gets a score out of 100.

| Evidence | Points |
|---|---|
| Amount equals what is left (within tolerance) | 45 |
| Amount merely fits what is left | 15 |
| Line items are alike | 0 to 40, by similarity |
| Invoice is dated on or after the order | 15 |

A PO is suggested only if it scores at least **70** and leads the next one by at least **20**. The lead matters as much as the score: two orders at 95 means the process does not know, and it should say so.

**An inferred PO never approves itself.** It saves a person the search, but the person confirms. See [decision 7](decisions/0007-inferred-po-needs-a-person.md).

## Text similarity

Names and items are compared as sets of words, ignoring case, punctuation, plurals and words like "Inc". The score is twice the shared words divided by all words. It is easy to explain and good enough here. It would miss synonyms, such as "couch" and "sofa".

## Changing a threshold

All limits live under `app.policy` in `config/AppProperties.java` and can be set through configuration without touching a rule.
