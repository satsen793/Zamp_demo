# 4. An open model behind a standard API

**Date:** 1 January 2027 · **Status:** accepted; the host is still to be confirmed

## Situation
Messy layouts and scans need a model that reads text and images, without a paid subscription.

## Decision
Qwen, an open model, through the OpenAI-style chat-completions format. The default host is Groq with `qwen/qwen3.8-27b`. The address, model and key are settings.

## Why
- It accepts images, which scans need, and can be held to a JSON schema.
- Open weights mean the same model can run elsewhere, including on private hardware if invoices must not leave the company.
- Many hosts use this format, so changing host means changing settings, not code.

## Alternatives
- **A closed commercial model:** likely strong at this, but paid and tied to one vendor.
- **Running the model on the same server:** private, but it needs far more memory than a small instance has.
- **OCR and patterns only:** free, but every new layout is a new pattern. It is kept as the fallback ([5](0005-fallback-reader.md)).

## Cost
Hosted plans have daily and per-minute limits. The app has its own daily limit and falls back when the host refuses.
