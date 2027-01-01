# Decision log

One file for each choice that would be expensive to reverse, or that someone will ask about. Each gives the situation, the decision, the reasons, what was turned down, and what it costs.

| # | Decision | Area |
|---|---|---|
| 1 | [Spring Boot and React with Redux](0001-spring-boot-and-react.md) | Stack |
| 2 | [MySQL to run, H2 to test](0002-mysql-with-h2-for-tests.md) | Data |
| 3 | [AI reads, rules decide](0003-ai-reads-rules-decide.md) | AI |
| 4 | [An open model behind a standard API](0004-open-model-behind-a-standard-api.md) | AI |
| 5 | [A second reader without AI](0005-fallback-reader.md) | AI |
| 6 | [The worst check decides](0006-worst-check-wins.md) | Rules |
| 7 | [A guessed PO is never approved automatically](0007-inferred-po-needs-a-person.md) | Rules |
| 8 | [Doubt goes to review, not rejection](0008-review-over-reject.md) | Rules |
| 9 | [Lock the vendor while deciding](0009-vendor-lock-when-deciding.md) | Data |
| 10 | [Server-Sent Events for the live view](0010-server-sent-events.md) | Interface |
| 11 | [Two repositories](0011-two-repositories.md) | Structure |
| 12 | [One server with Docker Compose](0012-one-server-with-docker-compose.md) | Deployment |
| 13 | [Open to read, a code to change](0013-open-reading-coded-writing.md) | Security |
| 14 | [Work out the order balance, do not store it](0014-derived-balance.md) | Data |
| 15 | [Host only on the AWS Free account plan](0015-free-plan-only.md) | Deployment |
| 16 | [Settings of the live server](0016-server-settings.md) | Deployment |

## Smaller choices

| Choice | Reason |
|---|---|
| Amounts as `BigDecimal`, and as strings in JSON from the model | Floating point cannot hold 0.10 exactly |
| `REJECTED` is separate from `FAILED` | One judges the invoice; the other says no judgement was made |
| A bad file becomes a failed run, not only an HTTP error | The attempt and its reason stay in the history |
| A visible pause between stages, left out of the timings | People can follow the live view, and the numbers stay honest |
| The sample invoices take the same path as uploads | Nothing about them is known in advance, so they prove something |
| The seed history has invoices already paid | Each edge case can be shown alone, in any order |
| Loading sample data and the reset button are part of the app | A demo can be rehearsed and repeated |

## Adding one

Copy the newest file, take the next number, and add a line to the table. If it replaces an earlier decision, set the old one's status to "replaced by N" and leave the rest of it alone.
