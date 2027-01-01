# 13. Open to read, a code to change

**Date:** 1 January 2027 · **Status:** accepted

## Situation
The link will be shared with people who should not have to sign up. But anyone who finds it could use up the AI allowance or reset the data in the middle of a demo.

## Decision
Viewing needs nothing. Uploading, reviewing and resetting need one shared access code, which is set on the server.

## Why
- A viewer sees a working app straight away.
- One header and one filter are easy to understand and test.

## Alternatives
- **Full accounts:** right for real use, but a day's work that shows nothing about invoices.
- **No protection:** one curious visitor could spoil a live demo.

## Cost
A shared code does not say who someone is. Reviewer names are typed and not verified.
