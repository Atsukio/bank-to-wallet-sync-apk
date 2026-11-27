# How things work

The flows that cut across files. Where each piece lives is in [ARCHITECTURE.md](ARCHITECTURE.md).

## Capture

Linked app only → ignore words → `Parser.isNotice` (no amount, or ad/offer/reminder/unsuccessful wording: dropped) → duplicate check (hash, 2 min) → `RuleMatcher.pick` (none → UNPARSED) → `Parser.parse` (null → UNPARSED) → transfer match (`pairId`, no category) → `WalletCache.pick` → planned payment match (PLANNED with its own notification; uploads and opening the app with one held check Wallet, at most every 2 min, and close it once Wallet links a record) → PENDING with a "picked up" notification, or REVIEW (review mode, or `askNoCategory` with no category). → `Uploader.schedule` after the batch delay (2 min default; 0 sends at once).

- **Touch 'n Go Cash in** skips parsing: ignored if `cashInIgnored`, a transfer to the linked GO+ account, or held asking to ignore them.
- **ShopeePay top-ups** ("Top-up Completed", Shopee apps only, `MoneyPlus.isTopUp`) are ignored before anything else: the bank's own alert already recorded the payment out, and the alert has no direction word.
- **SPayLater** (Shopee or ShopeePay alerts only; a bank naming it is an ordinary alert) goes only to the SPayLater rule, read by `Parser.spayLater` (no currency sign). None linked → UNPARSED with "Ignore SPayLater payments?" (`spayLaterIgnored`, set there or in Shopee's ⋮ menu under Settings › Bank apps). Shopee "Payment" activity repeating one (same amount, within an hour) is dropped, or discarded if it came first and is unsent. A bill, offer or refund naming SPayLater is held, never sent to ShopeePay.

## Categories

Order, best evidence first: remembered choice (`categoryMemory`) → app category rules → Wallet record rules (longest keyword, same account; a keyword also matches ignoring spaces and punctuation, 4+ characters) → history guess (same payee or merchant, same income/expense type; transfers excluded).

- There is no fallback for a merchant none of these knows: the row is sent with no category, or held as REVIEW when `askNoCategory` is on. Wallet's own app suggests categories with its own model, which its REST API doesn't expose.
- Rules, categories and history are only fetched when an upload is online anyway; the same upload then gives uncategorised PENDING and REVIEW rows another pick.
- Wallet refuses its Transfer category on normal records: it's dropped from lists, and an upload error naming a category adds it to `refusedCategories` and re-picks.

## Edits and races

`Store.edit`/`approve` only touch PENDING/REVIEW and return false once sent ("Too late"); `ReviewReceiver` uses the same guards. Sent records change only through `patch` (newest wins; `editDone`/`editFailed` touch only the patch that was sent).

## Uploads

No response marks the batch `uncertain`, and `recordExists` checks Wallet (account, amount, ±2 min) before resending. 401/403 sets `authError`. Per-item results apply per row.

## App lock and edge-to-edge

`checkLock` in `onStart` after 60 s away; content hidden until success; any error finishes the screen. Every screen calls `applyInsets(root, scroll)`; app bars use `fitsSystemWindows`; screens with text fields use `adjustResize`; no `statusBarColor` in themes.
