package app.banksync

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Rec(
    val id: Long,
    val pkg: String,
    val account: String,
    val amount: Double?,
    val payee: String?,
    val note: String?,
    val date: String,
    val status: Int,
    val attempts: Int,
    val error: String?,
    val categoryId: String?,
    /** True when an earlier upload may have reached Wallet even though no answer came back. */
    val uncertain: Boolean,
    val categoryName: String? = null,
    /** Label ids from a Wallet rule, sent with the record. */
    val labelIds: List<String> = emptyList(),
    /** A [CategorySource] value, or null when nothing picked a category. */
    val categorySource: String? = null,
    /** Wallet's id for the record once sent, so a later transfer side can be bound to it. */
    val walletId: String? = null,
    /** The local id of the other side when this is one half of a transfer ([Transfers]). */
    val pairId: Long? = null,
    /** A note the user wrote for Wallet, used as is; blank means no note, null means build it from the alert. */
    val noteEdit: String? = null,
    /** The Wallet account this goes to as a transfer, when it was made one by hand or is a Cash in; null otherwise. */
    val transferTo: String? = null,
    /** Changes to a sent record still to reach Wallet: the body of a record PATCH, without the id. Null when none. */
    val patch: String? = null,
    /** The planned payment ([Planned]) this alert matched: Wallet's standing order id, the occurrence's due time and its name. */
    val planId: String? = null,
    val planDue: Long? = null,
    val planName: String? = null,
)

/**
 * Local queue. A row survives offline periods and process death until Wallet confirms it. A null
 * [name] is the in-memory queue that [Demo] fills.
 */
class Store private constructor(context: Context, name: String?) : SQLiteOpenHelper(context, name, null, 8) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE rec(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                hash TEXT NOT NULL, pkg TEXT NOT NULL, account TEXT NOT NULL,
                amount REAL, payee TEXT, note TEXT, date TEXT NOT NULL,
                status INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
                error TEXT, created INTEGER NOT NULL,
                uncertain INTEGER NOT NULL DEFAULT 0, categoryId TEXT, transferTo TEXT,
                posted INTEGER NOT NULL DEFAULT 0,
                categoryName TEXT, labelIds TEXT, categorySource TEXT,
                walletId TEXT, pairId INTEGER, noteEdit TEXT, patch TEXT,
                planId TEXT, planDue INTEGER, planName TEXT)"""
        )
        db.execSQL("CREATE INDEX rec_status ON rec(status)")
        db.execSQL("CREATE INDEX rec_hash ON rec(hash, created)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            db.execSQL("ALTER TABLE rec ADD COLUMN uncertain INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE rec ADD COLUMN categoryId TEXT")
            db.execSQL("ALTER TABLE rec ADD COLUMN transferTo TEXT")
        }
        if (old < 3) {
            // When the notification was posted. `date` can now be the (earlier) time written in the alert.
            db.execSQL("ALTER TABLE rec ADD COLUMN posted INTEGER NOT NULL DEFAULT 0")
        }
        if (old < 4) {
            db.execSQL("ALTER TABLE rec ADD COLUMN categoryName TEXT")
            db.execSQL("ALTER TABLE rec ADD COLUMN labelIds TEXT")
            db.execSQL("ALTER TABLE rec ADD COLUMN categorySource TEXT")
        }
        if (old < 5) {
            // Transfers: Wallet's id for a sent record, and the local id of the other side.
            db.execSQL("ALTER TABLE rec ADD COLUMN walletId TEXT")
            db.execSQL("ALTER TABLE rec ADD COLUMN pairId INTEGER")
        }
        if (old < 6) {
            // A note the user wrote while the record was waiting to send.
            db.execSQL("ALTER TABLE rec ADD COLUMN noteEdit TEXT")
        }
        if (old < 7) {
            // Changes to a sent record, waiting to be sent to Wallet.
            db.execSQL("ALTER TABLE rec ADD COLUMN patch TEXT")
        }
        if (old < 8) {
            // The planned payment an alert matched, held until it's marked paid in Wallet.
            db.execSQL("ALTER TABLE rec ADD COLUMN planId TEXT")
            db.execSQL("ALTER TABLE rec ADD COLUMN planDue INTEGER")
            db.execSQL("ALTER TABLE rec ADD COLUMN planName TEXT")
        }
    }

    fun isDuplicate(hash: String, windowMs: Long = 120_000): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM rec WHERE hash=? AND created>? LIMIT 1",
            arrayOf(hash, (System.currentTimeMillis() - windowMs).toString())
        ).use { it.moveToFirst() }

    /**
     * Catch-up duplicate check: do we already hold this alert? Compares the text hash and the posted
     * time (within two minutes, since banks re-post updates), over everything still in history.
     */
    fun hasSimilar(hash: String, epochMs: Long, windowMs: Long = 120_000): Boolean {
        readableDatabase.rawQuery("SELECT date, posted FROM rec WHERE hash=?", arrayOf(hash)).use { c ->
            while (c.moveToNext()) {
                // Compare on when the notification was posted; older rows only have the record date.
                val t = c.getLong(1).takeIf { it > 0 }
                    ?: runCatching { java.time.Instant.parse(c.getString(0)).toEpochMilli() }.getOrNull()
                    ?: continue
                if (kotlin.math.abs(t - epochMs) <= windowMs) return true
            }
        }
        return false
    }

    fun insert(
        hash: String, pkg: String, account: String, amount: Double?,
        payee: String?, note: String?, date: String, status: Int,
        error: String? = null, category: CategoryPick? = null, posted: Long = 0L, transferTo: String? = null,
        plan: Planned.Due? = null,
    ): Long {
        val v = ContentValues().apply {
            put("hash", hash); put("pkg", pkg); put("account", account); put("transferTo", transferTo)
            put("amount", amount); put("payee", payee); put("note", note)
            put("date", date); put("status", status); put("error", error)
            putCategory(category); put("posted", posted)
            put("planId", plan?.orderId); put("planDue", plan?.dueMs); put("planName", plan?.name)
            put("created", System.currentTimeMillis())
        }
        return writableDatabase.insert("rec", null, v)
    }

    private fun ContentValues.putCategory(c: CategoryPick?) {
        put("categoryId", c?.id); put("categoryName", c?.name)
        put("labelIds", c?.labelIds?.joinToString(",")); put("categorySource", c?.source)
    }

    /** Sets the category picked by the uploader for a record that had none, or only a guess; never over the user's choice. */
    fun setCategory(id: Long, c: CategoryPick) {
        val v = ContentValues().apply { putCategory(c) }
        writableDatabase.update("rec", v, "id=? AND (categoryId IS NULL OR categorySource=?)", arrayOf(id.toString(), CategorySource.GUESS))
    }

    /**
     * "Category looks right" on a sent guess: it counts as the user's choice from now on, and when it went with
     * the guess label, a change taking that label off ([SentEdit.dropLabels]) is queued. Returns false when the
     * record isn't a sent guess any more.
     */
    fun confirmGuess(id: Long): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val rec = get(id)?.takeIf {
                it.status == SYNCED && it.categorySource == CategorySource.GUESS && !SentEdit.deleting(it.patch)
            } ?: return false
            val v = ContentValues().apply {
                put("categorySource", CategorySource.MANUAL); putNull("labelIds")
                // Joins an earlier change Wallet refused without sending it again unasked: the row still says
                // "Wallet refused", and Try again sends both.
                SentEdit.dropLabels(rec)?.let { put("patch", it); if (rec.error == null) putNull("error") }
            }
            db.update("rec", v, "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    /** Drops the labels of a record still to send, after Wallet refused one; it goes again without them. */
    fun dropLabels(id: Long) {
        val v = ContentValues().apply { putNull("labelIds") }
        writableDatabase.update("rec", v, "id=? AND status IN ($PENDING,$REVIEW)", arrayOf(id.toString()))
    }

    /** Drops a category Wallet refused; the record stays queued and gets another pick before it goes. */
    fun clearCategory(id: Long) {
        val v = ContentValues().apply { putCategory(null) }
        writableDatabase.update("rec", v, "id=?", arrayOf(id.toString()))
    }

    /**
     * The user's changes to a record that hasn't gone yet. Returns false when it was sent (or removed)
     * in the meantime, so the change came too late.
     */
    fun edit(id: Long, account: String, category: CategoryPick?, noteEdit: String?, transferTo: String? = null): Boolean {
        val v = ContentValues().apply {
            put("account", account); putCategory(category); put("noteEdit", noteEdit); put("transferTo", transferTo)
        }
        return writableDatabase.update("rec", v, "id=? AND status IN ($PENDING,$REVIEW)", arrayOf(id.toString())) > 0
    }

    fun pending(limit: Int): List<Rec> = query("status=$PENDING", "id", limit)

    /** Held for approval with no category yet: another look once Wallet's rules and history are fresh. */
    fun reviewWithoutCategory(): List<Rec> = query("status=$REVIEW AND categoryId IS NULL AND amount IS NOT NULL AND pairId IS NULL AND transferTo IS NULL", "id", 50)

    fun recent(limit: Int): List<Rec> = query(null, "id DESC", limit)

    /** Sent records whose category is still a guess, newest first ([confirmGuess]); not one being removed from Wallet. */
    fun guesses(): List<Rec> =
        query("status=$SYNCED AND categorySource='${CategorySource.GUESS}'", "id DESC", 200).filterNot { SentEdit.deleting(it.patch) }

    /** Sent records with no category, newest first, that could still get one ([Recheck]). */
    fun uncategorised(): List<Rec> =
        query("status=$SYNCED AND categoryId IS NULL AND walletId IS NOT NULL AND patch IS NULL", "id DESC", 200).filter(Recheck::open)

    /** Wallet ids of every sent record here whose category is still a guess. */
    fun guessWalletIds(): Set<String> =
        readableDatabase.rawQuery(
            "SELECT walletId FROM rec WHERE walletId IS NOT NULL AND categorySource=?", arrayOf(CategorySource.GUESS)
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }

    fun get(id: Long): Rec? = query("id=$id", "id", 1).firstOrNull()

    fun counts(): IntArray {
        val out = IntArray(STATUSES)
        readableDatabase.rawQuery("SELECT status, COUNT(*) FROM rec GROUP BY status", null).use {
            while (it.moveToNext()) out[it.getInt(0)] = it.getInt(1)
        }
        return out
    }

    /** Like [counts], for records captured at or after [ms]. */
    fun countsSince(ms: Long): IntArray {
        val out = IntArray(STATUSES)
        readableDatabase.rawQuery("SELECT status, COUNT(*) FROM rec WHERE created>=? GROUP BY status", arrayOf(ms.toString())).use {
            while (it.moveToNext()) out[it.getInt(0)] = it.getInt(1)
        }
        return out
    }

    /** Removes a record the user doesn't want sent, unless it has gone already. Returns whether it was removed. */
    fun discardWaiting(id: Long): Boolean =
        writableDatabase.delete("rec", "id=? AND status IN ($PENDING,$REVIEW)", arrayOf(id.toString())) > 0

    /** Drops the raw notification text once Wallet has the record. */
    fun markSynced(ids: List<Long>) = exec("status=$SYNCED, note=NULL, noteEdit=NULL, error=NULL, uncertain=0", ids)

    /**
     * Like [markSynced] for one record, keeping Wallet's id for it when the answer had one, and the note
     * Wallet got ([sentNote], blank for none) so "Edit in Wallet" starts from it.
     */
    fun markSynced(id: Long, walletId: String?, sentNote: String? = null) {
        val v = ContentValues().apply {
            put("status", SYNCED); putNull("note"); put("noteEdit", sentNote); putNull("error"); put("uncertain", 0)
            walletId?.let { put("walletId", it) }
        }
        writableDatabase.update("rec", v, "id=?", arrayOf(id.toString()))
    }

    /**
     * Records that could be the other side of a transfer: captured with an amount between [fromIso] and
     * [toIso] (alert times, ISO UTC, so they compare as text), not already paired, and not failed.
     */
    fun transferCandidates(fromIso: String, toIso: String): List<Rec> =
        query(
            "pairId IS NULL AND amount IS NOT NULL AND status IN ($PENDING,$REVIEW,$SYNCED) " +
                "AND date>='$fromIso' AND date<='$toIso'",
            "id", 50
        )

    /** Marks [a] and [b] as the two sides of one transfer. */
    fun pair(a: Long, b: Long) {
        // A matched pair is the transfer; neither side also goes to an account by itself.
        writableDatabase.execSQL("UPDATE rec SET pairId=$b, transferTo=NULL WHERE id=$a")
        writableDatabase.execSQL("UPDATE rec SET pairId=$a, transferTo=NULL WHERE id=$b")
    }

    /** "Not a transfer": both sides go back to being normal records, and a transfer to an account is dropped. */
    fun unpair(id: Long) {
        writableDatabase.execSQL("UPDATE rec SET pairId=NULL, transferTo=NULL WHERE id=$id OR pairId=$id")
    }

    fun markUncertain(ids: List<Long>) = exec("uncertain=1", ids)

    fun clearUncertain(id: Long) = exec("uncertain=0", listOf(id))

    fun markFailed(ids: List<Long>, error: String) {
        if (ids.isEmpty()) return
        val v = ContentValues().apply { put("status", FAILED); put("error", error) }
        writableDatabase.update("rec", v, "id IN (${ids.joinToString(",")})", null)
    }

    /** Counts a failed upload attempt and gives up on rows that hit [max]. */
    fun bumpAttempts(ids: List<Long>, max: Int) {
        if (ids.isEmpty()) return
        val list = ids.joinToString(",")
        val db = writableDatabase
        db.execSQL("UPDATE rec SET attempts=attempts+1 WHERE id IN ($list)")
        db.execSQL(
            "UPDATE rec SET status=$FAILED, error='Gave up after ' || attempts || ' attempts' " +
                "WHERE id IN ($list) AND attempts>=$max"
        )
    }

    /**
     * Queues a record the user approved. Only one still waiting for approval moves, so a stale Send
     * button can't re-queue something already sent or discarded. Returns whether it moved.
     */
    fun approve(id: Long): Boolean {
        val v = ContentValues().apply { put("status", PENDING); put("attempts", 0); putNull("error") }
        return writableDatabase.update("rec", v, "id=? AND status=$REVIEW", arrayOf(id.toString())) > 0
    }

    /** "Don't send yet": a waiting record waits for approval instead. Returns false when it went meanwhile. */
    fun holdBack(id: Long): Boolean {
        val v = ContentValues().apply { put("status", REVIEW) }
        return writableDatabase.update("rec", v, "id=? AND status=$PENDING", arrayOf(id.toString())) > 0
    }

    /**
     * Transfer sides held for review although a transfer needs no category: the earlier side of a pair
     * captured by older versions kept its "no category" hold. Only called with review mode off.
     */
    fun pairedReviews(): List<Long> = query("status=$REVIEW AND pairId IS NOT NULL", "id", 50).map { it.id }

    fun setStatus(id: Long, status: Int) {
        val v = ContentValues().apply { put("status", status); put("attempts", 0); putNull("error") }
        writableDatabase.update("rec", v, "id=?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("rec", "id=?", arrayOf(id.toString()))
    }

    /** An alert kept as "not understood" because no rule gave it an account, with what capture needs to try again. */
    class Held(val id: Long, val hash: String, val text: String, val posted: Long)

    fun heldWithoutAccount(pkg: String): List<Held> =
        readableDatabase.rawQuery(
            "SELECT id, hash, note, posted FROM rec WHERE status=$UNPARSED AND account='' AND pkg=? AND note IS NOT NULL ORDER BY id",
            arrayOf(pkg)
        ).use { c ->
            buildList { while (c.moveToNext()) add(Held(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))) }
        }

    /** (posted time, alert text) of the alerts from [pkg] posted at or after [sinceMs], for spotting copies of one. */
    fun postedNotesSince(pkg: String, sinceMs: Long): List<Pair<Long, String>> =
        readableDatabase.rawQuery(
            "SELECT posted, note FROM rec WHERE pkg=? AND posted>=? AND note IS NOT NULL ORDER BY id DESC LIMIT 200",
            arrayOf(pkg, sinceMs.toString())
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) }
        }

    /**
     * (id, posted time, alert text) of [pkg]'s records posted at or after [sinceMs] that haven't gone to Wallet and
     * aren't half of a transfer: the ones [discardCopy] may remove.
     */
    fun waitingNotesSince(pkg: String, sinceMs: Long): List<Triple<Long, Long, String>> =
        readableDatabase.rawQuery(
            "SELECT id, posted, note FROM rec WHERE pkg=? AND posted>=? AND note IS NOT NULL AND pairId IS NULL " +
                "AND walletId IS NULL AND status IN ($PENDING,$REVIEW,$UNPARSED) ORDER BY id DESC LIMIT 200",
            arrayOf(pkg, sinceMs.toString())
        ).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getLong(0), c.getLong(1), c.getString(2))) }
        }

    /** Removes a record found to repeat another alert, only while it still hasn't gone to Wallet. */
    fun discardCopy(id: Long): Boolean =
        writableDatabase.delete(
            "rec", "id=? AND pairId IS NULL AND walletId IS NULL AND status IN ($PENDING,$REVIEW,$UNPARSED)", arrayOf(id.toString())
        ) > 0

    /** Turns a "not understood" row into a normal queued record using values the user supplied. */
    fun fix(id: Long, account: String, amount: Double, payee: String?, category: CategoryPick?) {
        val v = ContentValues().apply {
            put("account", account); put("amount", amount); put("payee", payee)
            putCategory(category); put("status", PENDING); put("attempts", 0); putNull("error")
        }
        writableDatabase.update("rec", v, "id=?", arrayOf(id.toString()))
    }

    /** Turns a held "not understood" row into a queued transfer of [amount] (signed) from [account] to [toAccount]. */
    fun makeTransfer(id: Long, account: String, amount: Double, toAccount: String) {
        val v = ContentValues().apply {
            put("account", account); put("amount", amount); put("transferTo", toAccount)
            putCategory(null); put("status", PENDING); put("attempts", 0); putNull("error")
        }
        writableDatabase.update("rec", v, "id=? AND status=$UNPARSED", arrayOf(id.toString()))
    }

    /** Alerts held because they matched a planned payment. */
    fun planned(): List<Rec> = query("status=$PLANNED", "id", 200)

    /** Wallet ids of every record this phone knows in Wallet. */
    fun walletIds(): Set<String> =
        readableDatabase.rawQuery("SELECT walletId FROM rec WHERE walletId IS NOT NULL", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }

    /** The planned-payment occurrences ([Planned.Due.key]) already matched by an alert, held or done. */
    fun plannedKeys(): Set<String> =
        readableDatabase.rawQuery("SELECT planId, planDue FROM rec WHERE planId IS NOT NULL AND planDue IS NOT NULL", null).use { c ->
            buildSet { while (c.moveToNext()) add(Planned.key(c.getString(0), c.getLong(1))) }
        }

    /**
     * The planned payment was marked paid in Wallet, which made [paid]'s record: the held row is done, as
     * if sent, and shows what Wallet has (payee, else [fallbackPayee]; note; category), so it can be edited
     * or removed there like one. Returns false when it isn't held any more.
     */
    fun paidInWallet(id: Long, paid: Planned.Paid, fallbackPayee: String? = null): Boolean {
        val category = paid.categoryId.takeIf { it.isNotEmpty() }
            ?.let { CategoryPick(it, paid.categoryName.ifEmpty { "Category" }, emptyList(), CategorySource.PLANNED) }
        val v = ContentValues().apply {
            put("status", SYNCED); put("walletId", paid.recordId); putNull("error")
            paid.payee.ifBlank { fallbackPayee }?.let { put("payee", it) }
            // Wallet's note as is; blank means it has none.
            putNull("note"); put("noteEdit", paid.note); putCategory(category)
        }
        return writableDatabase.update("rec", v, "id=? AND status=$PLANNED", arrayOf(id.toString())) > 0
    }

    /**
     * "Send anyway" or "This isn't a planned payment": a held row goes on as [status] (waiting or for
     * approval), no longer tied to the planned payment. Returns false when it isn't held any more.
     */
    fun unplan(id: Long, status: Int): Boolean {
        val v = ContentValues().apply {
            put("status", status); put("attempts", 0); putNull("error"); putNull("planId"); putNull("planDue"); putNull("planName")
        }
        return writableDatabase.update("rec", v, "id=? AND status=$PLANNED", arrayOf(id.toString())) > 0
    }

    fun retryFailed(): Int {
        val v = ContentValues().apply { put("status", PENDING); put("attempts", 0); putNull("error") }
        return writableDatabase.update("rec", v, "status=$FAILED AND amount IS NOT NULL", null)
    }

    /** Clears sent and not-understood rows, keeping sent ones whose changes are still on their way to Wallet. */
    /** Removes every not-understood row (never a sent or waiting one); returns how many went. */
    fun clearUnparsed(): Int = writableDatabase.delete("rec", "status=$UNPARSED", null)

    fun clearHistory() {
        writableDatabase.delete("rec", "status IN ($SYNCED,$UNPARSED) AND $NOTHING_TO_SEND", null)
    }

    fun purge(keepDays: Int) {
        val cutoff = System.currentTimeMillis() - keepDays * 86_400_000L
        writableDatabase.delete("rec", "status IN ($SYNCED,$UNPARSED) AND $NOTHING_TO_SEND AND created<?", arrayOf(cutoff.toString()))
    }

    /**
     * "Edit in Wallet": applies the user's changes to a sent record here, and queues [changes]
     * ([SentEdit.changes]: a null value clears the field) over any not sent yet, newer values winning.
     * Only a record Wallet gave an id for, and not being removed from Wallet, can be changed. A change
     * Wallet refused is merged too, and the whole goes again.
     */
    fun editSent(
        id: Long, amount: Double, payee: String?, category: CategoryPick?, note: String?, account: String,
        changes: Map<String, Any?>,
    ): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val rec = get(id)?.takeIf { it.status == SYNCED && it.walletId != null && !SentEdit.deleting(it.patch) } ?: return false
            val merged = rec.patch?.let { org.json.JSONObject(it) } ?: org.json.JSONObject()
            changes.forEach { (k, v) -> merged.put(k, v ?: org.json.JSONObject.NULL) }
            val v = ContentValues().apply {
                put("amount", amount); put("payee", payee); putCategory(category); put("noteEdit", note); put("account", account)
                put("patch", if (merged.length() == 0) null else merged.toString()); putNull("error")
            }
            db.update("rec", v, "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    /** Sent records with changes (or a removal) still to reach Wallet, leaving out ones Wallet refused. */
    fun edits(limit: Int): List<Rec> = query("status=$SYNCED AND patch IS NOT NULL AND walletId IS NOT NULL AND error IS NULL", "id", limit)

    /** "Remove from Wallet": queues the deletion of a sent record; the row goes once Wallet has done it. */
    fun deleteSent(id: Long): Boolean {
        val v = ContentValues().apply { put("patch", SentEdit.deletePatch()); putNull("error") }
        return writableDatabase.update("rec", v, "id=? AND status=$SYNCED AND walletId IS NOT NULL", arrayOf(id.toString())) > 0
    }

    /** Sends a change (or removal) Wallet refused once more, as it is. */
    fun retryEdit(id: Long): Boolean {
        val v = ContentValues().apply { putNull("error") }
        return writableDatabase.update("rec", v, "id=? AND patch IS NOT NULL", arrayOf(id.toString())) > 0
    }

    /** Forgets a change or removal not yet in Wallet. What this phone shows stays as the user left it. */
    fun dropEdit(id: Long) {
        val v = ContentValues().apply { putNull("patch"); putNull("error") }
        writableDatabase.update("rec", v, "id=? AND status=$SYNCED", arrayOf(id.toString()))
    }

    /** Wallet has the changes in [sent] (the patch as it was sent); a newer edit made meanwhile stays queued. */
    fun editDone(id: Long, sent: String) {
        writableDatabase.execSQL("UPDATE rec SET patch=NULL, error=NULL WHERE id=? AND patch=?", arrayOf<Any>(id, sent))
    }

    /**
     * Wallet refused [sent]: it stays here, no longer sent, and the row says why, so the user can try
     * again, change it or forget it. A newer edit made meanwhile isn't touched; it goes as usual.
     */
    fun editFailed(id: Long, sent: String, error: String) {
        writableDatabase.execSQL("UPDATE rec SET error=? WHERE id=? AND patch=?", arrayOf<Any>(error, id, sent))
    }

    private fun exec(set: String, ids: List<Long>) {
        if (ids.isEmpty()) return
        writableDatabase.execSQL("UPDATE rec SET $set WHERE id IN (${ids.joinToString(",")})")
    }

    private fun query(where: String?, order: String, limit: Int): List<Rec> {
        val out = ArrayList<Rec>()
        readableDatabase.query(
            "rec",
            arrayOf(
                "id", "pkg", "account", "amount", "payee", "note", "date", "status", "attempts", "error",
                "categoryId", "uncertain", "categoryName", "labelIds", "categorySource", "walletId", "pairId", "noteEdit", "transferTo", "patch",
                "planId", "planDue", "planName",
            ),
            where, null, null, null, order, limit.toString()
        ).use {
            while (it.moveToNext()) {
                out += Rec(
                    it.getLong(0), it.getString(1), it.getString(2),
                    if (it.isNull(3)) null else it.getDouble(3),
                    it.getString(4), it.getString(5), it.getString(6),
                    it.getInt(7), it.getInt(8), it.getString(9),
                    it.getString(10), it.getInt(11) == 1,
                    it.getString(12), it.getString(13)?.split(',')?.filter { s -> s.isNotEmpty() }.orEmpty(),
                    it.getString(14), it.getString(15), if (it.isNull(16)) null else it.getLong(16),
                    it.getString(17), it.getString(18), it.getString(19),
                    it.getString(20), if (it.isNull(21)) null else it.getLong(21), it.getString(22),
                )
            }
        }
        return out
    }

    companion object {
        const val PENDING = 0
        const val SYNCED = 1
        const val FAILED = 2
        const val UNPARSED = 3
        const val REVIEW = 4
        /** Matched a planned payment: not sent, so marking it paid in Wallet doesn't put it in twice ([Planned]). */
        const val PLANNED = 5
        private const val STATUSES = 6

        /** Rows that history clearing may drop: nothing queued for Wallet, or only a change Wallet refused. */
        private const val NOTHING_TO_SEND = "(patch IS NULL OR error IS NOT NULL)"

        @Volatile
        private var instance: Store? = null

        @Volatile
        private var demo: Store? = null

        /** The real queue. Capture, upload and notification buttons always use this one. */
        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext, "queue.db").also { instance = it }
        }

        /** What the screens show: the demo queue while [Demo] runs, otherwise the real one. */
        fun shown(context: Context): Store = (if (Demo.active) demo else null) ?: get(context)

        fun newDemo(context: Context): Store {
            demo?.close()
            return Store(context.applicationContext, null).also { demo = it }
        }

        fun demoOrNull(): Store? = demo

        fun dropDemo() {
            demo?.close()
            demo = null
        }
    }
}
