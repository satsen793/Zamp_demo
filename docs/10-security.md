# 10. Security

## What could go wrong

```mermaid
flowchart LR
    subgraph Outside
        V[Anyone with the link]
        I[Hostile invoice]
        M[Model host]
    end
    V -->|access code for changes| App
    I -->|size, pages, type checks| App
    I -->|text inside| M
    M -->|strict schema, grounding,<br/>no power to decide| App
    App --> DB[(MySQL, no open port)]
```

| Threat | Defence |
|---|---|
| A stranger finds the link and processes, approves or resets | The access code is needed for every change, and is compared in constant time. Reading stays open so that the link works for a viewer |
| A stranger runs up the AI bill | The access code, and a daily limit on AI reads (80 by default) |
| Invoice fraud: a changed bank account | Compared with the vendor record; always goes to a person |
| Instructions hidden in an invoice | The model can only fill in fields. Java decides |
| A huge or malicious file | 5 MB limit, 5 pages, PDF signature check, time limits on OCR and AI |
| A malicious file name | Folders and special characters are removed; the name is never used as a path |
| Script injection through invoice text | React escapes everything it shows; the PDF is served with `nosniff` |
| SQL injection | All queries use bound parameters; wildcards in searches are escaped |
| Secrets in the repository | Keys and passwords come from `.env`, which Git ignores |
| Server errors that reveal internals | A general message for the user, the detail in the log |

## What this version does not have

- **User accounts.** A reviewer types a name, and nothing proves it is theirs. A real deployment needs single sign-on, and a rule that the person who submits an invoice cannot approve it.
- **Limits by amount.** Real finance teams require a second approval above a certain sum.
- **Privacy from the model host.** With AI on, invoice text and scans are sent to the host. The data here is made up. For real invoices, use a host with a suitable agreement, or run the model yourself; only the address changes ([decision 4](decisions/0004-open-model-behind-a-standard-api.md)).
- **Full bank numbers hidden everywhere.** The vendor list masks them. The reading of an invoice shows what is printed on it, and so does the PDF.
