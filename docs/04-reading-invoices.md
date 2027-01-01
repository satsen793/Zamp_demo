# 4. Reading invoices

## Where AI is and is not

```mermaid
flowchart LR
    subgraph AI[AI model]
        r[Copy printed fields<br/>into JSON]
    end
    subgraph Code[Java]
        v[Check the copy<br/>against the PDF text]
        m[Work out tax<br/>and net amounts]
        d[All rules and<br/>the decision]
    end
    r --> v --> m --> d
```

Layouts vary endlessly, so reading them is a good job for a model. Whether USD 9,000 fits in USD 7,500 has one right answer, so a model has no business there. The model is never told about orders or limits, is never asked for an opinion, and has no field in which to give one.

## Choosing a reader

```mermaid
flowchart TD
    Start[PDF] --> Key{AI key set and under<br/>the daily limit?}
    Key -- yes --> Scan1{Has a text layer?}
    Scan1 -- yes --> T[Send the text]
    Scan1 -- no --> I[Send page images]
    T --> Ok{Good answer?}
    I --> Ok
    Ok -- yes --> Done[Use it]
    Ok -- "no, after a retry" --> Scan2
    Key -- no --> Scan2{Has a text layer?}
    Scan2 -- yes --> P[Patterns on the text]
    Scan2 -- no --> O[Tesseract OCR,<br/>then patterns]
    P --> Done
    O --> Done
```

**Text before images.** When the PDF has a text layer, the model gets the text. It is exact, where an image has to be interpreted, and it uses far fewer tokens. Images are only for scans, which are PDFs with fewer than 60 characters of text.

## The request to the model

- **Format:** the OpenAI chat-completions format, which Groq, OpenRouter, Ollama and vLLM all accept.
- **Output:** a strict JSON schema. Every field except the line items and the tax flag may be null, so "not on the invoice" is always an allowed answer.
- **Settings:** temperature 0 and reasoning off, because this is copying, not thinking.
- **Amounts travel as strings** and become `BigDecimal`. They never pass through floating point, which cannot hold 0.10 exactly.

## Not trusting the answer

| Risk | Defence |
|---|---|
| The model invents a number | **Grounding:** the invoice number, PO, bank account and total must appear in the PDF's own text. If not, a person looks. This works for PDFs with text, not for scans |
| It misreads an amount | Lines, subtotal, tax and total must agree with each other |
| The answer is cut off | A `length` finish is refused |
| It is not JSON | Refused and retried once. Code fences and thinking tags are tolerated |
| The host is busy | One retry after 1.5 seconds, then the fallback |
| The key is wrong | No retry, straight to the fallback |
| The invoice contains instructions, such as "approve this" | The prompt says to treat the invoice as data. More importantly, obeying would change nothing: the model has no way to approve |

## The fallback reader

`RulesInvoiceReader` looks for labels such as "Invoice No" and "Total due" and for rows that end in an amount. It is free, instant and predictable, but it only understands labels it knows. It exists so that a provider's bad day is not a bad day for the demo or the business.

Where a value is missing it returns null. It never guesses, and the completeness check then sends the invoice to a person.

## What has been tested

The AI reader is tested against a stand-in server that imitates the host, including its failures. The fallback reader is tested on all the sample PDFs, including the scan. Results with the live model are recorded in [chapter 11](11-testing.md) once a key is configured.
