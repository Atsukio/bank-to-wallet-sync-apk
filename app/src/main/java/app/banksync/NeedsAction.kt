package app.banksync

/**
 * The text behind "Copy items that need you": every row that is failed, waiting for approval or not
 * understood, laid out so it can be pasted into a chat and fixed from there (a parser change, a rule).
 *
 * Masked by default, best effort: digits become 9, the payee becomes MERCHANT_A, B, ... and capitalised
 * words in the alert text are hidden, which keeps the wording a parser fix needs. Look it over before
 * sharing; [full] is for the owner's own use.
 */
object NeedsAction {
    private val statuses = intArrayOf(Store.UNPARSED, Store.REVIEW, Store.FAILED)

    /** Words that stay readable when masked: bank wording and currency, not names. */
    private val keep = setOf(
        "RM", "MYR", "USD", "SGD", "ATM", "POS", "QR", "FPX", "TNG", "GO", "IBG", "DEBIT", "CREDIT", "CARD",
        "DUITNOW", "SPAYLATER", "AM", "PM", "MY", "OTP", "CASH", "IN", "OUT", "EWALLET",
    )

    /** The rows this covers, oldest first. */
    fun rows(all: List<Rec>): List<Rec> = all.filter { it.status in statuses }.sortedBy { it.id }

    fun text(all: List<Rec>, full: Boolean): String {
        val rows = rows(all)
        if (rows.isEmpty()) return "Nothing needs attention."
        val names = LinkedHashMap<String, String>()
        val out = StringBuilder("Bank to Wallet: ${rows.size} item${if (rows.size == 1) "" else "s"} needing attention")
        out.append(if (full) " (full details)\n" else " (masked)\n")
        rows.forEachIndexed { i, r ->
            val payee = r.payee?.takeIf { it.isNotBlank() }
            val label = if (full || payee == null) payee else names.getOrPut(payee.lowercase()) { "MERCHANT_${letter(names.size)}" }
            out.append("\n#${i + 1} ${statusName(r.status)}\n")
            out.append("app: ${r.pkg}\n")
            out.append("when: ${mask(r.date, full)}\n")
            if (r.amount != null) out.append("amount: ${mask(String.format(java.util.Locale.US, "%.2f", r.amount), full)}\n")
            if (label != null) out.append("payee: $label\n")
            if (!r.error.isNullOrBlank()) out.append("why: ${text(r.error, payee, label, full)}\n")
            if (!r.note.isNullOrBlank()) out.append("alert: ${text(r.note, payee, label, full)}\n")
        }
        return out.toString().trimEnd()
    }

    /** One value from the alert or an error, masked unless [full]; a known payee is swapped for its placeholder first. */
    private fun text(value: String, payee: String?, label: String?, full: Boolean): String {
        if (full) return value
        var s = value
        if (payee != null && label != null) s = s.replace(payee, label, ignoreCase = true)
        return mask(s, false)
    }

    /** Digits to 9, links and addresses out, capitalised words that aren't bank wording hidden. */
    fun mask(value: String, full: Boolean): String {
        if (full) return value
        var s = value.replace(Regex("""https?://\S+|\S+@\S+"""), "[link]")
        s = s.replace(Regex("""\d"""), "9")
        return s.replace(Regex("""\b[A-Z][A-Za-z*&'-]{2,}\b""")) { m ->
            val w = m.value
            when {
                w.startsWith("MERCHANT_") -> w
                w.uppercase() in keep -> w
                // Sentence-start words like "Your" or "Payment" are wording, not names: only all-caps
                // words and words mixing capitals inside (BrandName) are hidden.
                w == w.uppercase() || w.drop(1).any { it.isUpperCase() } -> "XXX"
                else -> w
            }
        }
    }

    private fun letter(i: Int): String = if (i < 26) ('A' + i).toString() else "${'A' + i / 26 - 1}${'A' + i % 26}"

    private fun statusName(s: Int) = when (s) {
        Store.UNPARSED -> "Couldn't read"
        Store.REVIEW -> "Waiting for approval"
        else -> "Failed"
    }
}
