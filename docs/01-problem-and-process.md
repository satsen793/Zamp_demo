# 1. The problem and the process

## The problem

A mid-size company gets hundreds of vendor invoices a month, by email, as PDFs. Someone in accounts payable opens each one, finds the purchase order (PO), compares the numbers and decides whether to pay. The work is repetitive, and the mistakes are expensive: paying twice, paying too much, or paying a fraudster.

Three things make it harder than it looks:

- **The documents are messy.** Every vendor has a different layout. Some invoices are scans. Some bundle everything into one line, or hide the tax inside the price.
- **The match is not always given.** The PO number may be missing, or one PO may be billed across several invoices.
- **The decision has to be explained.** "The system said no" is not an answer to give a vendor or an auditor.

## Who it is for

| Person | What they need | What they get |
|---|---|---|
| Accounts payable clerk | To stop checking the easy ones | Clean invoices are approved without them |
| The same clerk, on a hard one | To know what is wrong without searching | The one failed check, the expected and actual values, and the PDF beside it |
| Finance manager | To see what is stuck and why | A dashboard with counts, reasons and history |
| Auditor | Proof of who decided what | An audit trail, with the automatic decision kept beside any human one |

## The process on one page

```mermaid
flowchart TD
    A[PDF arrives] --> B{Is it a readable PDF<br/>of 5 pages or fewer?}
    B -- no --> F([Could not finish,<br/>with the reason])
    B -- yes --> C[Read the fields]
    C --> D[Complete? Adds up?<br/>Sensible date?]
    D --> E[Vendor approved?<br/>Bank account the one on file?]
    E --> G{PO number<br/>on the invoice?}
    G -- yes --> H[Use that PO]
    G -- no --> I[Score the vendor's open POs]
    I --> I2{One clear winner?}
    I2 -- yes --> I3[Suggest it,<br/>never approve on it]
    I2 -- no --> I4[List the closest ones]
    H --> J[Seen before?]
    I3 --> J
    I4 --> J
    J --> K[Fits what is left on the PO?<br/>Prices as agreed?]
    K --> L{Worst result<br/>of all checks}
    L -- pass or note --> M([Approved])
    L -- review --> N([Needs review])
    L -- reject --> O([Rejected])
    N --> P[A person approves or rejects,<br/>with a name and a reason]
    M --> Q[(Ledger)]
    P -- approves --> Q
    Q -. uses up the PO and<br/>feeds the duplicate check .-> J
```

All checks run even after one has failed. A reviewer who fixes one problem should not then discover a second.

## What the three outcomes mean

| Outcome | Meaning | Money |
|---|---|---|
| Approved | Every check passed, or passed with a note | The invoice is posted to the ledger and uses up the PO |
| Needs review | Something a person could reasonably settle either way | Nothing moves until they do |
| Rejected | There is no reasonable case for paying: an exact duplicate, or a blocked vendor | Nothing moves |

**Rejected is deliberately rare.** Rejecting a good invoice damages a vendor relationship and wastes as much time as a bad payment. Where there is doubt, the answer is review.

## Assumptions

- Purchase orders are measured before tax, so the invoice amount before tax is what gets compared.
- "Approved" means ready to pay. Sending the payment belongs to a banking or ERP system.
- A vendor's record is trusted over the vendor's invoice.
- All companies, orders and invoices in the repository are made up.
