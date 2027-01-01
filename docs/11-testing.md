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

## Not tested yet

| Gap | Why |
|---|---|
| The live AI model | It needs a key. The same samples should then be run and the results recorded here |
| A wide range of real invoices | The samples are made up. Accuracy on real vendors has to be measured before anyone relies on it |
| Heavy load | Out of scope for a demo; see [chapter 13](13-limits-and-next-steps.md) |
