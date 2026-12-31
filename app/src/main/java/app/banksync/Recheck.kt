package app.banksync

import org.json.JSONObject

/**
 * "Categorise unknown records": another pick for sent records that went without a category, now that the app
 * may know their merchant. Only suggests; the user ticks what to use, and it goes as an Edit in Wallet.
 */
object Recheck {
    class Suggestion(val rec: Rec, val pick: CategoryPick)

    /** Whether [r] is in Wallet, can be changed from here, has no category and no change already on its way. */
    fun open(r: Rec) = SentEdit.editable(r) && r.categoryId == null && r.patch == null

    /**
     * Whether Wallet's record [o] really is uncategorised. Checked here as well as in the request, so a
     * category the user set in Wallet is never written over, even if Wallet ignored the filter.
     */
    fun uncategorised(o: JSONObject): Boolean {
        val c = o.optJSONObject("category") ?: return true
        return c.optString("id").isEmpty() || c.optString("name").contains("unknown", ignoreCase = true) ||
            c.optString("systemId").contains("unknown", ignoreCase = true)
    }

    /** What [pick] finds for each of [recs] still without a category here and in Wallet ([unknownIds]). */
    fun suggest(recs: List<Rec>, unknownIds: Set<String>, pick: (Rec) -> CategoryPick?): List<Suggestion> =
        recs.filter { open(it) && it.walletId in unknownIds }.mapNotNull { r -> pick(r)?.let { Suggestion(r, it) } }

    /** [pick] as it's stored once the user accepted it: a guess they've seen and ticked is their own choice. */
    fun accepted(pick: CategoryPick) = CategoryPick(
        pick.id, pick.name, emptyList(), if (pick.source == CategorySource.GUESS) CategorySource.MANUAL else pick.source
    )
}
