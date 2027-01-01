# 9. API

Base path `/api`. JSON in and out, except uploads (multipart) and the live stream (SSE). If the server has an access code, every request that changes something needs the header `X-Access-Code`.

| Method | Path | Does | Success |
|---|---|---|---|
| POST | `/runs` | Upload a PDF in the field `file` | 202, `{"id": 1}` |
| GET | `/runs?status=&q=&page=&size=` | Search the history, newest first | 200 |
| GET | `/runs/{id}` | The run with its stages, checks, fields and audit trail | 200 |
| GET | `/runs/{id}/events` | Live stream; one `run` event per change | 200, SSE |
| GET | `/runs/{id}/document` | The original PDF | 200 |
| POST | `/runs/{id}/review` | Approve or reject | 200, the updated run |
| GET | `/dashboard` | Counts, rates and top reasons | 200 |
| GET | `/purchase-orders` | Orders with what is billed and left | 200 |
| GET | `/vendors` | Vendors, with accounts masked | 200 |
| GET | `/samples` | The sample invoices | 200 |
| GET | `/samples/{id}/file` | A sample's PDF | 200 |
| POST | `/samples/{id}/run` | Process a sample exactly like an upload | 202 |
| GET | `/config` | Whether AI is on, which model, whether a code is needed | 200 |
| POST | `/demo/reset` | Delete all runs and restore the seed data | 204 |

Health is at `/actuator/health`, reachable only inside the server.

## Examples

```bash
BASE=http://localhost:8080

# Upload and keep the id
ID=$(curl -s -F 'file=@src/main/resources/samples/clean.pdf;type=application/pdf' $BASE/api/runs | jq .id)

# Watch it happen
curl -N $BASE/api/runs/$ID/events

# The decision and why
curl -s $BASE/api/runs/$ID | jq '.run.status, .run.summary'

# Settle a review
curl -s -X POST $BASE/api/runs/$ID/review -H 'Content-Type: application/json' \
  -d '{"action":"APPROVE","reviewer":"Asha","note":"Confirmed by phone","poNumber":"PO-2026-0155"}'
```

A review needs `action`, `reviewer` and `note`. Optional: `poNumber` to choose another order, `invoiceNumber` to fill in a missing one, and `acknowledge: true` to accept a problem that appeared after the run.

## Errors

Errors follow RFC 9457 problem details. `detail` is written for the person using the app and is shown to them as it is.

```json
{"status": 409, "title": "Conflict", "detail": "This invoice is not waiting for review. Its status is APPROVED."}
```

| Status | When |
|---|---|
| 400 | No file, missing reviewer or reason, unknown filter |
| 401 | Access code missing or wrong |
| 404 | No such run or sample |
| 409 | Already settled, already approved, or a new problem has appeared. With `canAcknowledge: true`, the reviewer may insist |
| 413 | File over 5 MB |
| 422 | Approval is impossible as it stands: unknown vendor, no amount, no invoice number, or no order |
| 503 | The processing queue is full |

A file that is not really a PDF is **accepted with 202 and then fails as a run**. The attempt and its reason then appear in the history, where someone can find them.
