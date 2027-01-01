# 6. Edge cases

The four edge cases share one property: **each invoice looks correct on its own.** A tired person on a Friday afternoon would approve every one. The problem only shows when the invoice is compared with something else.

| Case | What gives it away | Compared with |
|---|---|---|
| Split order over its total | The sum of three invoices | Earlier invoices |
| Resent under a new number | The same month billed twice | Earlier invoices |
| Scan with no PO | Nothing says which order | All open orders |
| Changed bank account | One number | The vendor record |

## 1. A split order goes over its total

Order `PO-2026-0142` is for USD 30,000, billed in stages.

```mermaid
xychart-beta
    title "PO-2026-0142, USD billed so far (the order is for 30,000)"
    x-axis ["After invoice 1", "After invoice 2", "After invoice 3"]
    y-axis "USD" 0 --> 35000
    bar [12000, 22500, 31500]
    line [30000, 30000, 30000]
```

The third invoice is for 9,000: 7,500 as agreed, plus a 1,500 surcharge nobody ordered. Comparing 9,000 with 30,000 passes. Comparing it with the 7,500 that is left does not.

**Result:** needs review, "over by USD 1,500.00", with the earlier total shown.

## 2. The same charge under a new number

Cobalt's November hosting was paid as `CC-5521`. Now `CC-5548` arrives: new number, new date, same month, same amount. The number check finds nothing, and the order has USD 52,800 left, so the balance check passes too.

What makes this hard is its twin. `CC-5590` has the same vendor and the same amount, and is **legitimate**, because it is for December.

```mermaid
flowchart LR
    Paid[CC-5521<br/>November, 4,800<br/>paid]
    A[CC-5548<br/>November, 4,800] -->|same month| R([Needs review])
    B[CC-5590<br/>December, 4,800] -->|new month| OK([Approved])
    Paid --- A
    Paid --- B
```

A rule that flagged every repeated amount would stop every subscription every month, and people would learn to click past it. So the sample set includes both, and the process has to get both right.

**Result:** review, not rejection, because two real charges for one month are possible.

## 3. A scan with no PO number

A tilted, grainy scan from Harbor Print. There is no text inside the PDF and no PO on the page. Harbor has two open orders.

| | PO-2026-0155, banners | PO-2026-0160, lobby sign |
|---|---|---|
| Amount | Exactly what is left: 45 | Fits: 15 |
| Items | Match: 40 | No match: 0 |
| Date | After the order: 15 | After the order: 15 |
| **Score** | **100** | **30** |

**Result:** needs review with `PO-2026-0155` already chosen. The reviewer confirms instead of searching.

## 4. A changed bank account

Vendor, order, amount and prices are all perfect. The invoice adds: "Our banking details have changed." This is how business email compromise works. The attacker copies a real invoice and changes only where the money goes.

**Result:** needs review, with both accounts shown by their last four digits, and advice to call the vendor on a number already on file. The invoice's own phone number may belong to the attacker.

## Also included

| Sample | Shows |
|---|---|
| Clean invoice | The happy path. Run it twice and the second is rejected as a duplicate |
| Genuine monthly repeat | The twin of case 2, approved |
| Bundled, tax included, no number | USD 3,942 with 8% tax inside becomes USD 3,650 before tax, which matches the order. The missing invoice number still needs a person |
