# How things work

The flows that cut across files. Where each piece lives is in [ARCHITECTURE.md](ARCHITECTURE.md).

## Capture

Linked app only → ignore words → `Parser.isNotice` (no amount, or ad/offer/reminder/limit/unsuccessful or approval-prompt wording: dropped) → duplicate check (hash, 2 min) → `RuleMatcher.pick` (none → UNPARSED) → `Parser.parse` (null → UNPARSED) → transfer match (`pairId`, no category) → `WalletCache.pick` → planned payment match (PLANNED with its own notification; uploads and opening the app with one held check Wallet, at most every 2 min, and close it once Wallet links a record) → PENDING with a "picked up" notification, or REVIEW (review mode, or `askNoCategory` with no category). → `Uploader.schedule` after the batch delay (2 min default; 0 sends at once).

- **Set as transfer by hand:** the review dialog ("Review and change", "Change account…") offers any unpaired waiting record, money out ("Transfer to") or in ("Transfer from"), as a transfer with another Wallet account (`transferTo`, sent as `pairingMode: new`). Money in is unverified against Wallet.
- **Touch 'n Go Cash in** skips parsing: ignored if `cashInIgnored`, a transfer to the linked GO+ account, or held asking to ignore them.
- **ShopeePay top-ups** ("Top-up Completed", Shopee apps only, `MoneyPlus.isTopUp`) are ignored before anything else: the bank's own alert already recorded the payment out, and the alert has no direction word. **Sweeps to Money+** ("swept to Money+", `MoneyPlus.isSweep`) are ignored there too: the user's own balance moved.
- **SPayLater** (Shopee or ShopeePay alerts only; a bank naming it is an ordinary alert) goes only to the SPayLater rule, read by `Parser.spayLater` (no currency sign). None linked → UNPARSED with "Ignore SPayLater payments?" (`spayLaterIgnored`, set there or in Shopee's ⋮ menu under Settings › Bank apps). Shopee "Payment" activity repeating one (same amount, within an hour) is dropped, or discarded if it came first and is unsent. A bill, offer or refund naming SPayLater is held, never sent to ShopeePay.

## Categories

Order, best evidence first: remembered choice (`categoryMemory`) → app category rules → Wallet record rules (longest keyword, same account; a keyword also matches ignoring spaces and punctuation, 4+ characters) → history guess (same payee or merchant, same income/expense type; transfers excluded) → with `guessCategories` on (default), `CategoryGuess`: a payee word the user's past records agree on, else `MerchantList` mapped to a standard Wallet category (never a custom one). If that category is hidden or spelled differently, `CategoryGuess.resolve` tries telling words, then a related one (pharmacy → health care). **Test the parser** says why there was no guess.

- A guess (`CategorySource.GUESS`) is sent straight away with `guessLabelId` (chosen or created in Settings › Categories; none by default), since Wallet's own "awaiting categorization" state (`waitForAssign`) can't be set through the API. Home shows "Guessed"; the sheet's "… looks right" makes it MANUAL, remembers it for the merchant and queues a PATCH removing the label (`labelIds: {remove}`); changing it in Edit in Wallet removes the label too. A waiting guess gives way to real evidence at upload time (`Store.setCategory` overwrites only null or GUESS). ⋮ › Check guessed categories lists every open guess, with "All look right". Until a label choice is made (`guessLabelChosen`), Home shows a "Label guessed categories?" card once guesses exist, and a guessed record's sheet links to the setting.
- ⋮ › Categorise unknown records (`Recheck`, shown while a sent record has no category): refreshes the cache if it's old, asks Wallet which records are still uncategorised (`categoryId=unknown`, checked again on the answer, so a category set in Wallet is never overwritten), and lists what `Categorizer.pick` finds now from the payee and note. What stays ticked is queued through `Store.editSent`; an accepted guess becomes MANUAL, is remembered and gets no guess label.
- Open guesses never become history: `categorisedHistory` skips their Wallet ids (`Settings.guessedIds`, kept after rows are purged, dropped once decided), records with the guess label, and Wallet's own `waitForAssign` records. `fromWords` needs 3 agreeing records and ignores common name and payment words. Settings › Guess new merchants shows how many `StdCategory` names were found on the account and lists every one that wasn't.
- If Wallet refuses a record over a label, and it carries the guess label, the label setting is cleared and the record goes again without it; a label-only PATCH refused because the label is gone counts as done (`labelRefused` wants "not found", "archived" and the like; other label errors are real refusals). Decided in `UploadOutcome`. What Wallet said against the label (create, send, remove) is kept in `guessLabelProblem` and shown under Guess new merchants until a label is picked again.
- With guessing off, or nothing matching, the row is sent with no category, or held as REVIEW when `askNoCategory` is on (a guess counts as a category).
- Rules, categories and history are only fetched when an upload is online anyway; the same upload then gives uncategorised (or guessed) PENDING and uncategorised REVIEW rows another pick.
- Wallet refuses its Transfer category on normal records: it's dropped from lists, and an upload error naming a category adds it to `refusedCategories` and re-picks.

## Edits and races

`Store.edit`/`approve` only touch PENDING/REVIEW and return false once sent ("Too late"); `ReviewReceiver` uses the same guards. Sent records change only through `patch` (newest wins; `editDone`/`editFailed` touch only the patch that was sent).

## Uploads

No response marks the batch `uncertain`, and `recordExists` checks Wallet (account, amount, ±2 min) before resending. 401/403 sets `authError`. Per-item results apply per row.

## App lock and edge-to-edge

`checkLock` in `onStart` after 60 s away; content hidden until success; any error finishes the screen. Every screen calls `applyInsets(root, scroll)`; app bars use `fitsSystemWindows`; screens with text fields use `adjustResize`; no `statusBarColor` in themes.
