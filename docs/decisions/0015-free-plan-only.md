# 15. Host only on the AWS Free account plan

**Date:** 1 January 2027 · **Status:** accepted

## Situation
This is a demo with no budget. A forgotten server must not turn into a bill.

## Decision
Create AWS resources only while the account is on the Free account plan, and never upgrade it. If the plan is Paid or cannot be confirmed, nothing is created.

## Why
- On the Free plan AWS [does not charge](https://docs.aws.amazon.com/awsaccountbilling/latest/aboutv2/free-tier-plans.html). When the credit or the six months run out, the account closes.
- That is a guarantee from the plan itself. It does not depend on anyone noticing in time.

## Alternatives
- **Paid plan with a budget alert:** an alert reports spending after it happens. It does not prevent it.
- **Paid plan, relying on credit:** anything past the credit is billed.

## Cost
The site goes offline when the credit or the six months end, and AWS deletes the data 90 days later. For a demo that is the right way to fail. Anything worth keeping must be backed up first.
