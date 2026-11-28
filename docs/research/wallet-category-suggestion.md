# How Wallet suggests categories, and what the API exposes

Orchestration task, 2026-11-26. One Haiku web-research pass over public BudgetBakers pages. Several help pages returned 403 to a direct fetch, so those claims come from search snippets only.

## The app (company claims, not verified in the app)

- The Wallet feature page says its AI "learns from your habits and automatically categorizes new transactions". It doesn't say what it learns from (history, a merchant database, or both), nor how it treats an unknown merchant.
- Help centre, Automatic Rules: keyword rules set a category and optionally labels, matched against the note or payee, and they override the built-in AI. They apply to bank-synced records, not manual ones; file imports use the note, then the payee.
- Help centre, Categories: machine learning sorts records, but not into custom categories.
- Pages are roughly 8 to 12 months old.

## The REST API (spec read in full)

- No suggestion, prediction or auto-categorise endpoint.
- `GET /v1/api/record-rules` lists the rules (`keywords`, `category`, `labels`, `fromAccountId`, `toAccountId`); `DELETE /v1/api/{type}` accepts `record-rules`. Whether POST or PATCH exist for rules wasn't clear.
- `GET /v1/api/records` takes `categoryId=unknown` to find uncategorised records.
- `Record.counterParty` is the only merchant-like field (payee of an expense, payer of income).
- Wallet's MCP docs describe an assistant suggesting categories for uncategorised records through the API. That is an assistant doing it, not an API feature.

## Unclear

What the "AI" uses for an unseen merchant, whether a bank-synced record is categorised before the user sees it, whether a rule applies retroactively.

**Consequence:** the app can't ask Wallet for a suggestion. Anything beyond the user's own rules and history has to be this app's own logic. See [category-guessing.md](category-guessing.md).
