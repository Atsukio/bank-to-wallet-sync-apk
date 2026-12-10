# Why a new merchant gets no category

Orchestration task, 2026-11-26. One Opus read-only trace of the code, checked against the source by the main session.

**Finding:** no step can guess a category for a merchant the user has no evidence for. The app reuses a remembered choice, the user's app rules, their Wallet rules, or a past Wallet record for the same merchant. With none of those, `Categorizer.pick` returns null, and `CategorizerTest.nothingKnownGivesNoCategory` pins that. Wallet's own app suggests categories with its own model, which the REST API doesn't expose (see [wallet-category-suggestion.md](wallet-category-suggestion.md)).

## Where a never-seen merchant ends with no category

| Step | Needs |
| --- | --- |
| Remembered choice | A merchant key (two words, or one of 5+ letters) the user once picked by hand with "Always use this" ticked. |
| App rules | A rule whose words appear in the alert; first match wins, not longest. |
| Wallet rules | A keyword that is a substring of the alert text, same account or none. One page of 200 rules, transfer rules dropped. |
| History guess | A categorised Wallet record in the last 180 days (up to 5 pages of 200) of the same type, whose `counterParty` or note matches the payee. Short single-word brands (such as a three-letter chain) only match whole. No payee (Cash in) means no guess. |

Then `askNoCategory` on holds it as REVIEW; off, it is sent uncategorised and Wallet shows Unknown.

## Gaps found

- **Held rows were never re-picked** once the cache filled; only PENDING rows were. Fixed in `fa7fcb7` (`Store.reviewWithoutCategory`, run by the next upload).
- **Wallet keywords were matched as written**, so "grab food" missed "GRABFOOD". Fixed in `fa7fcb7` (also matches ignoring spaces and punctuation, 4+ characters).
- **A failed categories call threw away the rules fetched just before it.** Fixed in `fa7fcb7`.
- Open: rules can be an hour old and history 12 hours old at capture time (a refresh happens only inside an upload); the fix dialog guesses with an empty account, so account-scoped Wallet rules can't match there; app rules take the first match but Wallet rules the longest; history errors aren't specific about 401/403.
- Not done, on purpose: a built-in keyword table or looser word-level history matching, because a wrong category sent to Wallet silently is worse than none. Owner's decision, revisited on 2026-12-10: both added, sent labelled rather than silently (see [category-guess.md](category-guess.md)).

## Test coverage gaps

`WalletCache`, `Uploader` and the listener have no unit tests. `CategorizerTest` doesn't cover short or single-word payees, a null payee with history present, or `CategoryMatcher` order versus length.
