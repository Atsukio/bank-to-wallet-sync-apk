# Wallet API notes

- Base `https://rest.budgetbakers.com/wallet`, paths `/v1/api/...`. Read the spec (`/wallet/openapi`) instead of guessing; it's long, so ask about specific endpoints.
- Premium only, about 300 requests/hour. 409 = first sync running; 401/403 = bad token. Amount sign = income/expense. Lists paginate with `nextOffset`.
- POST max 50; PATCH and DELETE (`{"ids": [...]}`) max 10, answers per item (`results`, `errorType`); a transfer's two halves must be deleted together.
- No category suggestion endpoint. Record rules (`/record-rules`: keywords, category, labels, accounts) are the only categorisation automation it exposes, and Wallet doesn't apply them to records added through the API. `GET /records` takes `categoryId=unknown` for uncategorised ones. `counterParty` is the payee (expenses) or payer (income).
- `recordState` `waitForAssign` ("awaiting categorization") is read-only: create and PATCH take only `reconciled`, `cleared`, `uncleared`. Category `systemId` is an "envelope slug" (`food_and_drinks__groceries`), not enumerated in the spec; `group.id` is the root slug.
- Labels: `GET /labels`, `POST /labels` (`name` ≤ 80, optional colour; 100 labels at most), `PATCH /labels` (10). Record PATCH `labelIds` takes an array (replace all) or `{add, remove}`; `$clear` accepts `labelIds` but not alongside a value for it.
- Never call it against the owner's account from here (see the data rules in `AGENTS.md`).
