# 11. Testing

```mermaid
flowchart TB
    s[23 curl scenarios<br/>against the running containers and MySQL]
    a[API tests<br/>full process, real PDFs, H2]
    r[Reader tests<br/>sample PDFs, OCR, stand-in AI host]
    u[Rule tests<br/>plain Java, milliseconds]
    s --- a --- r --- u
```

| Layer | Where | Covers |
|---|---|---|
| Rules | `rules/RulesTest` | Every check, and both sides of each limit |
| Readers | `extract/ReadersTest` | Field reading, tax inside the price, OCR on the scan, and every way the AI host can fail |
| Access code | `web/AccessCodeFilterTest` | Reads are open, changes need the code |
| API | `web/ApiTest` | Each sample's decision **and its reason**, reviews, conflicts, parallel copies, bad input |
| Scenarios | `scripts/scenarios.sh` | The same from outside, with curl, on the real stack |
| Front end | the other repository | State changes, late answers, forms |

The back end has 102 tests and the front end 11.

## Principles

- **Check the reason, not only the result.** "Needs review" for the wrong reason is a bug that a status check would miss.
- **Test the edges of each limit.** 100.00 over is allowed, and 100.01 is not.
- **Time is fixed** in tests, so they do not start failing on some future date.
- **No test calls the real model.** A stand-in server gives the same answers every time, costs nothing, and can be told to fail.

## Why both H2 and MySQL

H2 starts in memory in moments, so tests are quick and need no setup. It is not MySQL, though: locking and isolation differ. The curl scenarios run on real MySQL for that reason.

## The scenario run

```bash
scripts/scenarios.sh http://localhost:8080 results.tsv
```

It uploads real files, waits for each decision, compares, and can write a table of request, payload, expected and actual results. It resets the demo data before and after, so do not point it at anything you want to keep.

## The live model

Three samples were run on the live server on 1 January 2027 with `qwen/qwen3.8-27b` on Groq. They cover the three kinds of input: clean text, awkward text, and a scan.

| Sample | Decision | Reading time | What it shows |
|---|---|---|---|
| Clean invoice | Approved, as expected | 1.0 s | Two lines, tax, PO and bank account all read |
| Bundled, tax included, no invoice number | Needs review, as expected | 0.5 s | Left the missing number empty instead of inventing one, and saw that tax is inside the price |
| Scan with no PO number | Needs review, as expected | 2.3 s | Read from the image. OCR took about 6 s on the same file |

This is one run of each, on made-up invoices. It shows that the connection and the schema work, not how accurate the model is. The other four samples have only been run with the fallback reader on the live server. The runs were kept few because of the host's limits on free use.

## Not tested yet

| Gap | Why |
|---|---|
| The live AI model on the other four samples, and repeated runs | The host's free limits. See above for what was run |
| A wide range of real invoices | The samples are made up. Accuracy on real vendors has to be measured before anyone relies on it |
| Heavy load | Out of scope for a demo; see [chapter 13](13-limits-and-next-steps.md) |
