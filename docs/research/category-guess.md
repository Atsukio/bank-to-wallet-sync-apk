# Guessing a category for a new merchant

Orchestration task, 2026-12-10. Asked: new merchants stay Unknown; follow Wallet's app, which assumes a category without marking it verified. Models: Haiku read the OpenAPI spec (two passes), Sonnet wrote `MerchantList` and its test, the main session (Opus) did the rest and reviewed the list.

## Findings

- Wallet's "not verified" state is `recordState: waitForAssign` ("awaiting categorization"). It is read-only: the API's create and PATCH take only `reconciled`, `cleared`, `uncleared`. So a record from the app can't look like one of Wallet's own suggestions.
- Labels can be listed, created (100 at most) and taken off one record with PATCH `labelIds: {remove: [...]}`, leaving its other labels. That makes a label the best visible marker.
- Category `systemId` is an envelope slug such as `food_and_drinks__groceries`; the spec lists no values.

## Owner's choices

Guess from a built-in merchant list and a looser history match; mark guesses with a Wallet label chosen in Settings; send straight away and show "Guessed" on Home, with confirm or change in the sheet.

## Done

`CategoryGuess` (word match on the user's records, then `MerchantList` resolved to a standard category), `CategorySource.GUESS`, the `guessCategories`/`guessLabelId` settings with a label picker that can create one, the "Guessed" pill, "… looks right" (remembers it, removes the label), label removal when Edit in Wallet decides a guess, and guesses replaced by real evidence before upload. Details in [BEHAVIOUR.md](../BEHAVIOUR.md).

## Review (Sonnet, read-only, same day)

Fixed in `46b678e`: a refused guess label only rescued the first record of a batch; any error mentioning "label" counted as the label being gone; unchecked guesses became history once their rows were purged (now `Settings.guessedIds`); two people sharing a first name could steer a word guess (now 3 records and a name list); confirming touched records being removed and resent refused edits; a few misfiring keywords. Left: "Forget my change" on a refused label removal leaves the label in Wallet.

## Follow-up (same day)

Sonnet split `MerchantList` into brands and hint words (Malay and English words for a kind of business, some as stems; a brand always wins) and added five standard categories. Main session: `UploadOutcome` (pure, tested upload decisions), Wallet's label errors shown in Settings, a one-time Home card offering a label, "(guessed)" in the sheet, a guessed demo record and `7-guessed.png`. Hint words most likely to misfire: workshop, hair, ayam, emas, baby. Dobi/laundry and furniture go to Home, garden (Wallet has no laundry category).

## Wider list (2026-12-31, main session, no agents)

A pharmacy stayed Unknown although "pharmacy" was listed, probably because its one Wallet category was hidden or named differently (not confirmed). Added `CategoryGuess.resolve` (telling words, then a related category), ten more standard categories (alcohol, charity, hobbies, lottery, rent, repairs, rentals, taxes, fines, charges; names from memory too) and several hundred words and brands. Left out because people or places share them: masjid, saman, diamond, normah, zara, bare "rental" and "specialist". The public spec (re-read) still lists no category names; hidden ones come back with `enabled: false`.

## Open

- `StdCategory` names are Wallet's default English names from memory; none confirmed against the app. A Haiku search (same day) found no public list: the help-centre article on categories answers 403 to fetches, and API projects use placeholder ids. `standard` therefore also accepts a unique system category with the same first word. Read the real names from Wallet's Settings › Categories. A wrong name only means that guess finds no category (it also tries the end of `systemId`). Check against Settings › Categories in Wallet.
- Not tried on a real account: the label PATCH, `POST /labels`, and how many new merchants the list catches.
- `docs/demo.gif` not retaken: the guessed demo row is below what it shows.
