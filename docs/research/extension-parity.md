# Category logic: Chrome extension vs this app

Orchestration task, 2026-11-26. One Haiku read-only comparison of `../bank-to-wallet-sync` and `Categorizer.kt` / `WalletCache.kt`. Not re-verified line by line; treat file references as pointers.

Both pick in the same order: remembered choice, Wallet rule (longest keyword, same account, transfer rules skipped), history guess (most common category, ties to the most recent). This app adds app-level "contains" rules between the first two, and a refused-categories list. Merchant-key normalisation, the 180-day history window, and giving transfers no category are the same.

| Behaviour | Extension | This app |
| --- | --- | --- |
| Memory key | the bank description | the payee |
| Memory size | capped at 500, oldest dropped | no cap |
| Text matched against Wallet rules | the bank description | the whole alert text |
| `sameDescription` | also matches any " · " part | no part check |
| History guess text | description, then its key | payee only; none without a payee |
| Income vs expense | amount < 0 is expense; records with no type count for both | amount > 0 is income; history must match exactly |
| History skips | unknown, void | unknown, void and transfers |
| Texts read from history | note, counterParty, payee, merchant, description, uncut | counterParty and note, cut to 120 characters |
| Rules / history cache | 5 min / 10 min | 60 min / 12 h, refreshed only on upload |
| Rules fetch fails | panel warns, rule categories off | silent, cached copy used |

Nothing in the extension guesses for an unknown merchant either, so the gap isn't a lost port. Possible follow-ups: cap the memory, keep untyped history records for both directions, read more history fields.
