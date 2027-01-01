#!/usr/bin/env bash
# Runs every scenario against a live server with curl and prints expected against actual.
# Usage: scripts/scenarios.sh [base-url] [results.tsv]     ACCESS_CODE=... if the server has one.
# It resets the demo data first and last. Needs curl and jq.
set -euo pipefail
BASE="${1:-http://localhost:8080}"; OUT="${2:-/dev/null}"
SAMPLES="$(cd "$(dirname "$0")/.." && pwd)/src/main/resources/samples"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
pass=0; fail=0
printf 'Type\tScenario\tRequest\tPayload\tExpected\tActual\tResult\tWhat the app said\n' > "$OUT"

# call METHOD PATH [curl args...] sets CODE and BODY
call() { local m="$1" p="$2"; shift 2
  CODE=$(curl -sS -o "$TMP/body" -w '%{http_code}' -X "$m" -H "X-Access-Code: ${ACCESS_CODE:-}" "$@" "$BASE$p"); BODY=$(cat "$TMP/body"); }
# record TYPE SCENARIO REQUEST PAYLOAD EXPECTED ACTUAL SAID
record() { local r=PASS; if [[ "$5" == "$6" ]]; then pass=$((pass+1)); else r=FAIL; fail=$((fail+1)); fi
  printf '%-4s  %-52s expected %-18s got %s\n' "$r" "$2" "$5" "$6"
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$1" "$2" "$3" "$4" "$5" "$6" "$r" "${7//$'\n'/ }" >> "$OUT"; }
# upload FILE: real multipart upload, then wait for the decision. Sets ID, STATUS, SAID
upload() { call POST /api/runs -F "file=@$1;type=application/pdf"; ID=$(jq -r .id <<<"$BODY")
  for _ in $(seq 120); do call GET "/api/runs/$ID"; STATUS=$(jq -r .run.status <<<"$BODY")
    [[ "$STATUS" == QUEUED || "$STATUS" == RUNNING ]] || break; sleep 0.5; done; SAID=$(jq -r .run.summary <<<"$BODY"); }
invoice() { upload "$SAMPLES/$3.pdf"; record "$1" "$2" "POST /api/runs" "$3.pdf" "$4" "$STATUS" "$SAID"; }
review() { call POST "/api/runs/$1/review" -H 'Content-Type: application/json' -d "$2"; }
# reply TYPE SCENARIO REQUEST PAYLOAD EXPECTED_HTTP
reply() { record "$1" "$2" "$3" "$4" "$5" "$CODE" "$(jq -r 'if type=="object" then (.detail // .run.summary // .status // "") else "" end' <<<"$BODY" 2>/dev/null || true)"; }

call POST /api/demo/reset; [[ $CODE == 204 ]] || { echo "Reset failed ($CODE): $BODY"; exit 1; }

invoice Happy "Clean invoice matches its order" clean APPROVED
invoice Happy "Monthly repeat for a new month" recurring APPROVED
invoice Edge  "Split order goes over its total" split-over NEEDS_REVIEW; SPLIT=$ID
invoice Edge  "Same charge sent again under a new number" resend NEEDS_REVIEW
invoice Edge  "Scan with no PO number" scan-no-po NEEDS_REVIEW; SCAN=$ID
invoice Edge  "Bank account changed" bank-change NEEDS_REVIEW; BANK=$ID
invoice Edge  "Bundled, tax included, no invoice number" messy NEEDS_REVIEW; MESSY=$ID
invoice Sad   "Same PDF uploaded twice" clean REJECTED
echo "this is not a pdf" > "$TMP/notes.pdf"; upload "$TMP/notes.pdf"
record Sad "Text file renamed to .pdf" "POST /api/runs" "notes.pdf" FAILED "$STATUS" "$SAID"

OK='"reviewer":"Asha","note":"Checked with the vendor"'
review "$SCAN" "{\"action\":\"APPROVE\",$OK}";  reply Review "Person confirms the suggested order" "POST /api/runs/{id}/review" "APPROVE" 200
review "$SCAN" "{\"action\":\"REJECT\",$OK}";   reply Review "Second decision on the same invoice" "POST /api/runs/{id}/review" "REJECT after APPROVE" 409
review "$SPLIT" "{\"action\":\"REJECT\",$OK}";  reply Review "Person rejects the overrun" "POST /api/runs/{id}/review" "REJECT" 200
review "$BANK" '{"action":"APPROVE"}';          reply Review "Approval with no name or reason" "POST /api/runs/{id}/review" "APPROVE only" 400
review "$MESSY" "{\"action\":\"APPROVE\",$OK}"; reply Review "Approval while the invoice number is missing" "POST /api/runs/{id}/review" "APPROVE" 422
review "$MESSY" "{\"action\":\"APPROVE\",\"invoiceNumber\":\"HP-0725\",$OK}"; reply Review "Approval with the number filled in" "POST /api/runs/{id}/review" "APPROVE, invoiceNumber HP-0725" 200

call POST /api/runs;                 reply Sad "Upload with no file" "POST /api/runs" "(empty)" 400
head -c 6500000 /dev/zero > "$TMP/big.pdf"
call POST /api/runs -F "file=@$TMP/big.pdf"; reply Sad "File over 5 MB" "POST /api/runs" "6.5 MB file" 413
call GET /api/runs/999999999;        reply Sad "Run that does not exist" "GET /api/runs/{id}" "999999999" 404
call GET '/api/runs?status=WRONG';   reply Sad "Unknown status filter" "GET /api/runs" "status=WRONG" 400
call GET '/api/runs?q=harbor';       record Happy "Search the history" "GET /api/runs" "q=harbor" 2 "$(jq -r .total <<<"$BODY")" ""
call GET /api/dashboard;             record Happy "Dashboard counts every run" "GET /api/dashboard" "" 9 "$(jq -r .total <<<"$BODY")" ""
call GET /api/purchase-orders;       record Happy "Order balance after one approval" "GET /api/purchase-orders" "PO-2026-0101" 0 "$(jq -r '.[]|select(.poNumber=="PO-2026-0101").remaining|floor' <<<"$BODY")" ""
LIVE=$(curl -sS -N --max-time 5 "$BASE/api/runs/$BANK/events" | grep -c '^event:run' || true)
record Happy "Live view stream opens with the current state" "GET /api/runs/{id}/events" "" 1 "$LIVE" ""

call POST /api/demo/reset
echo; echo "$pass passed, $fail failed"; [[ $fail == 0 ]]
