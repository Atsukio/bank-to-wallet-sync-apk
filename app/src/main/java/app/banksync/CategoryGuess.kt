package app.banksync

/**
 * A category for a merchant the user has no choice, rule or past record for, the way Wallet's own app
 * suggests one. Two steps, the user's own records first:
 * 1. [fromWords]: a distinctive word of the payee (such as "kopi" in a coffee shop's name) whose past
 *    records mostly share one category;
 * 2. [MerchantList]: built-in common merchants and words, mapped to Wallet's standard categories, so
 *    like Wallet's suggestions it never lands in a custom category.
 * A guess is sent with the user's guess label, so it can be checked; see [CategorySource.GUESS].
 */
object CategoryGuess {
    fun pick(payee: String, income: Boolean, history: List<PastRecord>, categories: List<WalletApi.Category>): WalletApi.Category? {
        fromWords(payee, income, history)?.let { (id, name) ->
            return categories.firstOrNull { it.id == id } ?: WalletApi.Category(id, name)
        }
        return MerchantList.match(payee, income)?.let { standard(it.walletName, categories) }
    }

    /**
     * The user's standard category called [walletName] (Wallet's English name), matched on its name or on
     * the end of its system id ("food_and_drinks__groceries"), ignoring case and punctuation. Custom
     * categories (no system id) are never picked, as in Wallet.
     */
    fun standard(walletName: String, categories: List<WalletApi.Category>): WalletApi.Category? {
        val want = norm(walletName)
        val system = categories.filter { it.systemId.isNotEmpty() }
        return system.firstOrNull { norm(it.name) == want }
            ?: system.firstOrNull { norm(it.systemId.substringAfterLast("__")) == want }
            ?: byFirstWord(walletName, system)
    }

    /**
     * Last resort, as Wallet's exact English names aren't published: the one system category whose name starts
     * with the same word ("Restaurants & fast food" for "Restaurant, fast-food"; 5+ letters compare by their
     * first five). Two or more such categories, or none, give null rather than a coin toss.
     */
    private fun byFirstWord(walletName: String, system: List<WalletApi.Category>): WalletApi.Category? {
        val first = words(walletName).firstOrNull() ?: return null
        val key = if (first.length >= 5) first.take(5) else first
        fun fits(name: String) = words(name).firstOrNull()?.let { if (key.length == 5) it.startsWith(key) else it == key } == true
        return system.filter { fits(it.name) }.singleOrNull()
    }

    /**
     * (category id, name) from past records of the same type sharing a word of [payee] with it: a word of
     * 4+ letters that isn't company boilerplate, payment wording or a common part of a person's name, found
     * whole in at least [MIN_RECORDS] records, two thirds of which have the same category. Of several such
     * words, the one with the most agreeing records wins.
     */
    fun fromWords(payee: String, income: Boolean, history: List<PastRecord>): Pair<String, String>? {
        val pool = history.filter { it.income == income }.map { it to it.texts.flatMap(::words).toSet() }
        var best: Triple<String, String, Int>? = null
        for (w in words(payee).filter { it.length >= 4 && it !in GENERIC }.distinct()) {
            val hits = pool.filter { w in it.second }.map { it.first }
            if (hits.size < MIN_RECORDS) continue
            val (id, n) = hits.groupingBy { it.categoryId }.eachCount().maxBy { it.value }
            if (n * 3 < hits.size * 2) continue
            if (best == null || n > best.third) best = Triple(id, hits.first { it.categoryId == id }.categoryName, n)
        }
        return best?.let { it.first to it.second }
    }

    /** The [StdCategory] names the built-in list can't find among [categories]; empty when all are there. */
    fun missing(categories: List<WalletApi.Category>): List<String> =
        StdCategory.entries.map { it.walletName }.filter { standard(it, categories) == null }

    /**
     * Whether a Wallet error for one record says a label isn't there any more (deleted or archived since it
     * was chosen). Any other label error, such as a body Wallet won't take, is a real refusal.
     */
    fun labelRefused(error: String?): Boolean = error != null && LABEL_GONE.containsMatchIn(error)

    private const val GONE = "not found|no longer|archived|deleted|does ?n[o']?t exist|unknown|no such"
    private val LABEL_GONE = Regex("label.{0,60}?($GONE)|($GONE).{0,40}?label", RegexOption.IGNORE_CASE)

    private fun words(s: String) = s.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")

    /** Fewer agreeing records than this could be chance: two people who share a first name, say. */
    private const val MIN_RECORDS = 3

    /** Words in many unrelated payees: company forms, places, payment wording, parts of people's names. */
    private val GENERIC = setOf(
        "bank", "cash", "money", "wallet", "ewallet", "topup", "reload", "bill", "bills", "transaction", "fund",
        "funds", "ahmad", "ahmed", "nurul", "noor", "hassan", "hasan", "ismail", "ibrahim", "aziz", "rahman",
        "rahim", "hamid", "abdullah", "yusof", "yusuf", "osman", "othman", "kumar", "devi", "wong",
        "chan", "chong", "cheng", "leong", "liew", "ling", "siew", "teoh", "chin", "yong",
        "berhad", "enterprise", "enterprises", "trading", "store", "stores", "shop", "mart", "services", "service",
        "resources", "holdings", "group", "malaysia", "kuala", "lumpur", "selangor", "johor", "penang", "jaya",
        "taman", "bandar", "centre", "center", "mall", "plaza", "city", "company", "international", "global",
        "industries", "marketing", "solutions", "station", "branch", "outlet", "online", "payment", "transfer",
        "duitnow", "binti", "mohd", "muhammad", "mohamad", "mohammad", "mohamed", "abdul", "siti", "sample", "demo",
    )
}
