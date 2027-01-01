# 5. A second reader without AI

**Date:** 1 January 2027 · **Status:** accepted

## Situation
The process must run live, on demand. A hosted model can be slow, over its limit or down at that moment.

## Decision
A pattern reader, with Tesseract OCR for scans, takes over when the model is unavailable. The run says which reader was used and why.

## Why
- A provider's outage becomes a footnote and not a failure.
- The whole app can be developed and tested with no key and no cost.
- Everything after reading is identical, so the fallback gets the same scrutiny.

## Alternatives
- **Fail and ask the person to retry:** honest, but the work stops.
- **A second model host:** good for production, but another account and another key.

## Cost
The fallback knows only common labels. An unusual layout ends up with a person, which is the right place for it.
