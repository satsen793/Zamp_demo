# Documentation

| Read this | To find out |
|---|---|
| [1. The problem and the process](01-problem-and-process.md) | What is being solved, for whom, and the process on one page |
| [2. Architecture](02-architecture.md) | The parts, how they fit, and how one invoice travels through them |
| [3. The pipeline](03-pipeline.md) | The eight stages, their states, and what happens when one fails |
| [4. Reading invoices](04-reading-invoices.md) | Where AI is used, where it is not, and how its answers are checked |
| [5. Decision rules](05-decision-rules.md) | Every rule, every threshold, and the reason for each |
| [6. Edge cases](06-edge-cases.md) | The four designed edge cases and why they were chosen |
| [7. Data model](07-data-model.md) | Tables, relationships, and what is derived instead of stored |
| [8. Concurrency and consistency](08-concurrency.md) | How two invoices at once cannot overspend one order |
| [9. API](09-api.md) | Every endpoint, with curl examples and errors |
| [10. Security](10-security.md) | What could go wrong and what stands in the way |
| [11. Testing](11-testing.md) | What is tested, how, and what is not |
| [12. Deployment](12-deployment.md) | The server, the containers, and how to operate them |
| [13. Limits and next steps](13-limits-and-next-steps.md) | What this version does not do |
| [Decision log](decisions/README.md) | Each important choice, its alternatives and its cost |

The front end has its own [documentation](https://github.com/satsen793/Zamp_demo_frontend/tree/main/docs).

## Keeping this current

Documentation changes in the same commit as the code it describes. When a choice would be expensive to reverse, or someone will later ask "why is it like this?", it gets a new file in `decisions/`. An old decision is never rewritten. A new one replaces it, and the old one is marked as replaced.
