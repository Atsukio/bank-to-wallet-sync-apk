package app.banksync

import android.content.Context
import android.os.Build

/** One released version: [code] matches `versionCode` in app/build.gradle.kts, [name] its `versionName`. */
class Release(val code: Int, val name: String, val date: String, val changes: List<String>)

/**
 * What changed in each version, newest first, written for the person using the app. Shipped inside
 * the app, so "What's new" works offline. Add an entry here whenever `versionCode` goes up.
 */
object Changelog {
    val releases = listOf(
        Release(
            20, "1.9.2", "31 Dec 2026",
            listOf(
                "Guessed categories know many more shops and words, in English and Malay, and new kinds of spending: rent, home repairs, taxes, fines, bank charges, car rental, charity, hobbies, lottery, and alcohol and tobacco.",
                "When your Wallet doesn't have the exact category for a shop, the guess now uses a closely related one, such as health care for a pharmacy, instead of leaving it Unknown.",
                "⋮ › Test the parser now says why no category was guessed.",
                "ShopeePay payments to a linked merchant now show the shop's name.",
                "Shopee alerts about money swept to Money+ are ignored, since nothing was spent.",
            )
        ),
        Release(
            19, "1.9.1", "22 Dec 2026",
            listOf(
                "Money you received can now be set as a transfer too. When you review a waiting record, pick \"Transfer from\" and the account it came from, and Wallet files it as a transfer instead of income.",
                "Payment approval prompts, such as \"Tap to confirm card payment\", are no longer added as payments: approving isn't paying, and a repeated prompt made a second record. The bank's own payment alert is still added.",
                "Bank notices about transaction limits and other announcements are ignored instead of being kept as \"Couldn't read\".",
            )
        ),
        Release(
            18, "1.9", "16 Dec 2026",
            listOf(
                "Guessed categories: a shop that no rule, earlier choice or past record knows now gets a category guessed from its name, such as \"Restoran\", \"Bengkel\" or \"Dobi\", well-known shops and your own past records. It shows as Guessed on the home screen.",
                "Tap a guessed record to confirm it (\"… looks right\") or change it. Your answer is remembered for that shop. ⋮ › Check guessed categories lists them all, with All look right to confirm the rest at once.",
                "Guesses can go to Wallet with a label you choose, so you can find and check them there too. Pick or create one in Settings › Categories › Guess new merchants, where guessing can also be turned off. Confirming or changing a guess takes the label off.",
                "A guess is never learned from as if you had chosen it, and if the label is deleted in Wallet, records still go through without it.",
            )
        ),
        Release(
            17, "1.8.2", "28 Nov 2026",
            listOf(
                "Copy items that need you: in the ⋮ menu, copy the items that couldn't be read, are waiting for approval or failed, ready to paste into a chat. Digits, merchant names and links are hidden unless you choose Full details.",
                "Discard not understood: in the ⋮ menu, clear every item the app couldn't read in one go.",
                "ShopeePay \"Top-up Completed\" alerts are ignored, since the bank's own alert already records the payment.",
                "Ryt Bank card payment prompts now show the shop's name instead of \"confirm\", and bank reward campaigns (such as \"win RM5 cashback\") are no longer read as money received.",
                "Categories: a Wallet rule keyword now matches even when the alert spaces it differently (\"grab food\" finds \"GRABFOOD\"), and items waiting for approval get another category check on the next upload.",
            )
        ),
        Release(
            16, "1.8.1", "11 Nov 2026",
            listOf(
                "SPayLater handling now applies only to alerts from Shopee and ShopeePay. A bank alert that names SPayLater, such as one from MAE, is treated like any other alert from that bank and no longer asks whether to ignore SPayLater payments.",
            )
        ),
        Release(
            15, "1.8", "7 Nov 2026",
            listOf(
                "SPayLater payments from the Shopee app go to their own Wallet account, never ShopeePay's. Link an account named SPayLater under Shopee in Settings › Bank apps. With none linked, the alert is held and you're asked whether to ignore SPayLater payments; you can change that any time in Shopee's ⋮ menu there.",
                "Shopee's \"Payment\" activity that repeats an SPayLater payment is skipped, so it isn't sent twice, whether you ignore SPayLater payments or not and whichever arrives first. Alerts about SPayLater bills, offers or refunds are held instead of being sent as payments.",
                "An SPayLater alert names no currency, so the notification says its amount is in the account's currency. Account lists now show each account's currency.",
                "Unsuccessful transfers (such as Touch 'n Go eWallet unsuccessful DuitNow alerts), declined transactions, Ryt Bank group notices, and app security or update prompts no longer show up as transactions that need you.",
            )
        ),
        Release(
            14, "1.7.1", "5 Nov 2026",
            listOf(
                "Shopee's Money+ notifications, such as \"Your bonus is in!\", can be cleared for you: in Settings › Bank apps, tap Shopee's ⋮ › Dismiss Money+ notifications. Its other notifications stay.",
            )
        ),
        Release(
            13, "1.7", "1 Nov 2026",
            listOf(
                "Planned payments: a transaction with the same account and amount as a planned payment in Wallet, within 3 days of its due date, isn't sent, so it's never in Wallet twice. The payee's name doesn't have to match; when two planned payments could be it, the one sharing a name with the alert wins. Mark the planned payment paid in Wallet and it shows here as done, with the payee, note and category Wallet has for it, or send it anyway. Turn it off in Settings › Capture.",
                "Pull down on the home screen, or use Check planned payments in the ⋮ menu, to check Wallet for planned payments marked paid.",
                "A week past its due date, a planned payment still not marked paid in Wallet asks whether to send it as a normal transaction.",
                "What needs you stands out: a faint amber behind transactions waiting on you, red behind ones that failed, and Need you turns red only when something failed.",
            )
        ),
        Release(
            12, "1.6", "31 Oct 2026",
            listOf(
                "A fresh look for the home screen: Recent activity is grouped by day, each transaction shows who, its category and time, with a small label only when it needs something (waiting, no category, approve, failed). Money out is no longer red; money in stays green.",
                "Tap a transaction for one sheet with its details and everything you can do: send it now, change it, hold it back, retry or remove it.",
                "Tap Waiting, Sent or Need you to see only those; tap again for everything. Send and Retry buttons appear only when there's something to send or retry.",
                "Pull down on the home screen to scan for missed alerts. Scan, Hide amounts and Clear sent history are in the ⋮ menu now.",
                "Settings › Alerts and privacy can turn off your wallpaper's colours (Android 12 and later) to keep the app's own teal.",
                "While a transaction's sheet is open nothing is sent to Wallet, so a transaction can't go before you've decided. Sending carries on when you close it, or after your batch delay passes without a tap. With the batch delay at 0, nothing is paused.",
                "Edit in Wallet: change the amount, payee, account, category or note of a transaction already sent. Your change replaces what Wallet has, and waits for a connection like everything else. Works for transactions sent from this version on, and for most sent since 1.4.",
                "Remove from Wallet: delete a sent transaction in Wallet from the same menu. Until it goes, you can keep it after all.",
                "If Wallet refuses a change, the transaction says why, and its menu lets you try again, change it or forget it.",
                "Settings say \"Saved\" as each change is saved. A typed value now saves when you press Done or move to another field, not only when you leave the screen.",
                "Bank apps are grouped, each with its accounts under it and the default one marked. Any bank app can now have a default account, and choosing a new one replaces the old.",
                "Each bank app account and category rule has a ⋮ menu to make it the default or remove it, instead of a delete button. Removing one can be undone straight after.",
                "New installs wait 2 minutes before sending, so a burst of alerts goes together and there's time to change one. Change it in Settings › Uploads (0 sends straight away).",
            )
        ),
        Release(
            11, "1.5.5", "30 Oct 2026",
            listOf(
                "Fixed shops with a dot in their name, such as a website (\"Sample.com\"), being cut short at the dot.",
            )
        ),
        Release(
            10, "1.5.4", "29 Oct 2026",
            listOf(
                "Bank notifications with no amount in them are skipped instead of showing as not understood. Turn off \"Skip ads and notices\" in Settings to keep them.",
            )
        ),
        Release(
            9, "1.5.3", "29 Oct 2026",
            listOf(
                "More bank ads are skipped, such as Ryt's \"keep earning interest\" reminders, instead of showing as not understood.",
                "Delete an alert the app couldn't read straight from its details, without opening Fix first.",
            )
        ),
        Release(
            8, "1.5.2", "28 Oct 2026",
            listOf(
                "Checked that transfer alerts are read the same whether they say DuitNow, Instant Transfer, IBG or another transfer method.",
            )
        ),
        Release(
            7, "1.5.1", "28 Oct 2026",
            listOf(
                "Fixed the details of an alert the app couldn't read showing its amount as −0.00. It now says the amount wasn't read.",
            )
        ),
        Release(
            6, "1.5", "28 Oct 2026",
            listOf(
                "Touch 'n Go Cash ins to GO+ become a transfer from your Touch 'n Go account to your GO+ account in Wallet. No GO+ account in Wallet? The app offers to ignore Cash ins instead, and Settings has a switch for it.",
                "A bank app with several accounts can have a default: tap one of its accounts in Bank apps (or tick the box when adding one) and alerts that name none of your accounts, such as some transfers, go there. Alerts naming an account ending you haven't linked are still held for you, and now say which ending it was.",
                "Alerts held because no account matched are tried again as soon as you link an account or set a default, so you don't have to fix them by hand.",
                "Fixed a transfer getting stuck waiting for you when its first side had no category.",
                "Tap anything in Recent activity to see its details: payee, account, category, note and status, with Fix, Review, Edit and Retry for ones not sent yet. Rows show the note Wallet will get.",
                "Edit the note Wallet gets while a record waits to send. Clear it to send no note.",
                "Shops and people you pay now go in Wallet's payee field, like people who send you money. The note repeats the name only when the alert gives a fuller one.",
                "ShopeePay alerts from the Shopee app are read, and more ads (promo codes, \"chip in\" offers) are skipped.",
                "Delete and drop buttons are red, and the home screen and Settings have icons.",
            )
        ),
        Release(
            5, "1.4", "25 Oct 2026",
            listOf(
                "Transfers between your own accounts: money out of one bank and the same amount into another within 5 minutes becomes one Wallet transfer, instead of an expense and an income. Tap one that's still waiting and choose \"Not a transfer\" if it got it wrong.",
                "\"Skip money Wallet already has\" is gone; matching transfers replaces it.",
                "A transfer between your accounts is one row in Recent activity (amount without a sign, \"Ryt → CIMB\" underneath) instead of two. Tap it (it has a small arrow) to open both sides underneath, and tap a side that is still waiting to change it; hold it to remove both.",
                "The send button says what it will do (\"Send 3 waiting\", greyed out as \"Nothing to send\" when nothing is waiting) and shows what it is doing: \"Waiting for network…\" or \"Sending…\" with a moving bar, then says how many were sent. Recent activity and the counts now update by themselves as uploads and new alerts land, without leaving the screen.",
                "Recent activity shows each bank's own icon with a clear status badge on its corner: green arrow for money in, red for money out, blue clock for waiting, amber for needs you, dark red for failed, purple for a transfer. Amounts are green when money comes in and red when it goes out.",
                "When everything is working, the status card at the top shrinks to its icon and \"Watching 2 bank apps\". Problems still show the full card with a button.",
                "The home screen now moves when things change: the status card morphs and fades its colour, the counts tick up or down with a bump, new activity rows drop in, and a row that changes state (waiting to sent) flashes and pops its badge. Turning off animations in Android settings turns these off.",
                "A \"Scan notifications\" button next to the send button scans for bank alerts still in your notification shade, so it is no longer in the menu.",
                "The large title is gone: a slim top bar with the logo on the left and Settings and the menu on the right, which gives you more room. A bin button beside the eye button clears sent history, and asks first, saying how many items it will remove.",
                "Fixed alerts whose time has no AM or PM (such as \"02:13:41\" for 2:13 PM) being dated twelve hours off, which also stopped them matching as a transfer.",
                "Long-press anything in Recent activity to remove it from the app (not from Wallet). Scan for missed alerts then picks it up again if the bank's notification is still there.",
                "Bank ads, login notices and bill reminders are skipped instead of showing as \"not understood\". Turn this off with \"Skip ads and notices\" in Settings.",
                "Fixed payments failing with \"is a system category\": Wallet's Transfer category is no longer suggested or offered, and a payment it was picked for goes with another category instead.",
            )
        ),
        Release(
            4, "1.3", "25 Oct 2026",
            listOf(
                "A notification when a bank alert couldn't be read, so it doesn't sit unnoticed in the app.",
                "A silent notification for each transaction picked up, with the amount, account and category, and Change or Don't send buttons until it goes. Turn it off in Settings › Alerts and privacy.",
                "Optional daily summary around 9 pm: how many went to Wallet and anything that needs you.",
                "Optional \"Ask when there's no category\": only those transactions wait for you to pick one.",
                "A bank app with a single rule now uses it even when the alert leaves out the card number, such as for transfers.",
                "When you enter an alert that matched no rule, you can have that account used for the rest of that app's alerts.",
                "Wallet notes keep a shop's full name as the alert wrote it, such as its phone number.",
                "Search when choosing a category: type part of its name or group, such as \"food\", to narrow the list.",
                "Alerts that couldn't be read now say why on the home screen, such as no bank-app rule matching.",
                "Notifications from the app no longer show amounts or payees on the lock screen.",
            )
        ),
        Release(
            3, "1.2", "24 Oct 2026",
            listOf(
                "Try the app with demo data: made-up bank apps and transactions, nothing read or sent. Start it from the menu or the first setup screen.",
                "Before you turn on notification access, the app now explains exactly what it reads and where it goes.",
                "The battery button now opens the app's own settings page; choose Battery › Unrestricted there.",
                "Transactions now go to Wallet as soon as there's a connection. You can still set a delay in Settings › Uploads.",
                "Fixed Wallet categories showing as \"false\" and looking repeated in the category list.",
            )
        ),
        Release(
            2, "1.1", "24 Oct 2026",
            listOf(
                "Wallet notes now hold just the payment details (who you paid and the reference) instead of the whole alert, or nothing when there are none.",
                "Shops you buy from and people you send money to go in the note; only people who send you money become Wallet payees.",
                "A payment in another currency keeps its original amount in the note, such as \"USD 25.00\".",
                "Bank apps have moved to Settings, so recent activity is higher up on the home screen.",
                "Tap the eye next to Recent activity to hide payees, amounts and categories.",
                "This \"What's new\" message, and the full list under Settings › About.",
            )
        ),
        Release(
            1, "1.0", "Oct 2026",
            listOf(
                "Reads bank-app alerts and adds them to Wallet, with an offline queue so nothing is lost.",
                "Categories from your choices, your rules, your Wallet rules and your past records.",
                "Ask before sending, app lock, and a scan for alerts missed while the app was off.",
            )
        ),
    )

    /** The installed `versionCode` and `versionName`. */
    fun installed(context: Context): Pair<Int, String> {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
        return code to info.versionName.orEmpty()
    }

    /** Releases newer than [seen] up to [installed]; what the user hasn't been told about yet. */
    fun since(seen: Int, installed: Int): List<Release> = releases.filter { it.code in (seen + 1)..installed }

    fun format(list: List<Release>): String = list.joinToString("\n\n") { r ->
        "${r.name} · ${r.date}\n" + r.changes.joinToString("\n") { "• $it" }
    }
}
