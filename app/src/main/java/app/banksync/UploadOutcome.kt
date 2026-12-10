package app.banksync

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * What Wallet's answer means for each record of an upload, decided apart from the database and network
 * so it can be tested. [Uploader] applies the result.
 */
object UploadOutcome {
    /** What to do with one new record after Wallet's per-item answer. */
    sealed class Record {
        object Sent : Record()
        /** A server hiccup: try again after the backoff. */
        object Retry : Record()
        /** Wallet wouldn't pair the transfer (its other side changed there, say): send it as a normal record. */
        object Unpair : Record()
        /** Wallet refuses [categoryId] on normal records (its Transfer category): never use it, pick again. */
        class RefuseCategory(val categoryId: String) : Record()
        /** The guess label is gone from Wallet: stop using it and send the record without labels. [error] is Wallet's word. */
        class DropGuessLabel(val error: String) : Record()
        class Failed(val message: String) : Record()
    }

    /**
     * The outcome for a record answered by [item] (null when Wallet's answer had no entry for it). [inPlan]:
     * it went as half of a transfer. [guessLabel]: the guess label as it was when the batch went, read once,
     * so every record carrying it is rescued even after the first clears the setting.
     */
    fun record(item: JSONObject?, inPlan: Boolean, labelIds: List<String>, guessLabel: String): Record {
        if (item == null) return Record.Failed("No result returned for this record")
        if (item.optBoolean("success")) return Record.Sent
        if (isTransient(item)) return Record.Retry
        if (inPlan) return Record.Unpair
        val error = item.opt("error")?.toString()
        error?.let { Categorizer.refusedCategory(it) }?.let { return Record.RefuseCategory(it) }
        if (guessLabel.isNotEmpty() && guessLabel in labelIds && CategoryGuess.labelRefused(error)) {
            return Record.DropGuessLabel(error.orEmpty())
        }
        return Record.Failed(error?.take(200) ?: "Rejected")
    }

    /** What to do with a queued change or removal of a sent record after Wallet's per-item answer. */
    sealed class Edit {
        /** Wallet has it, or what was wanted is already true. */
        object Done : Edit()
        /** No readable answer, or a server hiccup: it goes again after the backoff. */
        object Later : Edit()
        class Refused(val error: String?) : Edit()
    }

    /** The outcome for a change ([delete] false) or removal answered by [item]; [patch] is what was queued. */
    fun edit(item: JSONObject?, delete: Boolean, patch: String?): Edit {
        if (item == null || isTransient(item)) return Edit.Later
        val error = item.opt("error")?.toString()
        return when {
            item.optBoolean("success") -> Edit.Done
            // Already gone from Wallet is what a removal wanted.
            delete && SentEdit.gone(error) -> Edit.Done
            // So is a label taken off that Wallet no longer has (deleted since).
            !delete && SentEdit.labelsOnly(patch) && CategoryGuess.labelRefused(error) -> Edit.Done
            else -> Edit.Refused(error)
        }
    }

    fun isTransient(item: JSONObject): Boolean = item.optString("errorType") == "server_error" || when (val e = item.opt("error")) {
        is JSONObject -> e.optInt("status", e.optInt("code", 0)) >= 500
        is String -> e.contains("server", true) || e.contains("timeout", true)
        else -> false
    }

    /**
     * Wallet's per-item answers to a batch of [n], by input position (`inputIndex` when given), or null when
     * the body can't be read, in which case nobody can tell which records were made.
     */
    fun results(body: String, n: Int): Array<JSONObject?>? {
        val v = try { JSONTokener(body).nextValue() } catch (e: Exception) { return null }
        val arr = when (v) {
            is JSONArray -> v
            is JSONObject -> v.optJSONArray("results") ?: v.keys().asSequence().map { v.opt(it) }.filterIsInstance<JSONArray>().firstOrNull()
            else -> null
        } ?: return null
        val out = arrayOfNulls<JSONObject>(n)
        for (k in 0 until arr.length()) {
            val o = arr.optJSONObject(k) ?: continue
            val idx = if (o.has("inputIndex")) o.optInt("inputIndex") else k
            if (idx in 0 until n) out[idx] = o
        }
        return out
    }
}
