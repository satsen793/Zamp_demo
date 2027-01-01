# 3. AI reads, rules decide

**Date:** 1 January 2027 · **Status:** accepted

## Situation
A model could be given the invoice and the orders and asked, "should we pay this?"

## Decision
The model only copies fields from the page. Plain Java does all arithmetic, matching and deciding.

## Why
- **Explainable:** each decision is the sentence from the check that caused it, not a story told afterwards.
- **Repeatable:** the same fields give the same decision, every time.
- **Testable:** a limit can be tested on both sides to the cent.
- **Safe:** an invoice that says "approve this" is talking to something that cannot approve.
- **Cheap:** one model call for each invoice.

## Alternatives
- **The model decides:** more flexible on odd cases, but hard to audit and open to manipulation.
- **The model decides and rules check it:** then the rules are the real decision, so the model adds only doubt.

## Cost
A new kind of problem needs a new rule. Until it exists, the invoice should fall to a person through the existing checks.
