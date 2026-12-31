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
        return MerchantList.match(payee, income)?.let { resolve(it, categories) }
    }

    /**
     * The user's category for [kind]: its own, else the closest related one, so a pharmacy still lands under
     * health care when the drug-store category is hidden in Wallet. Null when none of them is there.
     */
    fun resolve(kind: StdCategory, categories: List<WalletApi.Category>): WalletApi.Category? =
        own(kind, categories) ?: NEAR[kind].orEmpty().firstNotNullOfOrNull { own(it, categories) }

    /**
     * The category for [kind] by exact name, else the one system category with a telling word of it anywhere in its
     * name or system id, else by first word (last, as "Health and beauty" starts like "Health care, doctor").
     */
    private fun own(kind: StdCategory, categories: List<WalletApi.Category>): WalletApi.Category? {
        exact(kind.walletName, categories)?.let { return it }
        val system = categories.filter { it.systemId.isNotEmpty() }
        return TELLING[kind].orEmpty().firstNotNullOfOrNull { stem ->
            system.filter { c -> words(c.name + " " + c.systemId.substringAfterLast("__")).any { it.startsWith(stem) } }.singleOrNull()
        } ?: byFirstWord(kind.walletName, system)
    }

    /** Why [pick] has no guess for [payee], in plain English for the parser test screen. */
    fun whyNot(payee: String?, income: Boolean, categories: List<WalletApi.Category>): String {
        if (payee.isNullOrBlank()) return "no merchant name was read, so there was nothing to guess from"
        val kind = MerchantList.match(payee, income) ?: return "nothing in the name says what kind of shop it is"
        if (categories.isEmpty()) return "looks like \"${kind.walletName}\", but your Wallet categories aren't loaded yet"
        return "looks like \"${kind.walletName}\", but no such category was found in your Wallet"
    }

    /**
     * The user's standard category called [walletName] (Wallet's English name), matched on its name or on
     * the end of its system id ("food_and_drinks__groceries"), ignoring case and punctuation. Custom
     * categories (no system id) are never picked, as in Wallet.
     */
    fun standard(walletName: String, categories: List<WalletApi.Category>): WalletApi.Category? =
        exact(walletName, categories) ?: byFirstWord(walletName, categories.filter { it.systemId.isNotEmpty() })

    private fun exact(walletName: String, categories: List<WalletApi.Category>): WalletApi.Category? {
        val want = norm(walletName)
        val system = categories.filter { it.systemId.isNotEmpty() }
        return system.firstOrNull { norm(it.name) == want }
            ?: system.firstOrNull { norm(it.systemId.substringAfterLast("__")) == want }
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
        StdCategory.entries.filter { own(it, categories) == null }.map { it.walletName }

    /**
     * Whether a Wallet error for one record says a label isn't there any more (deleted or archived since it
     * was chosen). Any other label error, such as a body Wallet won't take, is a real refusal.
     */
    fun labelRefused(error: String?): Boolean = error != null && LABEL_GONE.containsMatchIn(error)

    private const val GONE = "not found|no longer|archived|deleted|does ?n[o']?t exist|unknown|no such"
    private val LABEL_GONE = Regex("label.{0,60}?($GONE)|($GONE).{0,40}?label", RegexOption.IGNORE_CASE)

    /** Word starts that point to a category under another spelling, most telling first; each must fit one category only. */
    private val TELLING = mapOf(
        StdCategory.GROCERIES to listOf("grocer", "supermarket"),
        StdCategory.RESTAURANT to listOf("restaurant", "dining"),
        StdCategory.BAR_CAFE to listOf("cafe", "coffee"),
        StdCategory.TAXI to listOf("taxi"),
        StdCategory.DRUG_STORE to listOf("drug", "pharmac", "chemist"),
        StdCategory.HEALTH_CARE to listOf("doctor", "healthcare", "medic", "health"),
        StdCategory.STATIONERY to listOf("stationer"),
        StdCategory.JEWELS to listOf("jewel"),
        StdCategory.KIDS to listOf("kids", "children"),
        StdCategory.GIFTS_JOY to listOf("joy"),
        StdCategory.PHONE to listOf("phone", "mobile"),
        StdCategory.STREAMING to listOf("streaming"),
        StdCategory.SOFTWARE to listOf("software", "apps"),
        StdCategory.ENERGY_UTILITIES to listOf("utilit", "energy"),
        StdCategory.CLOTHES to listOf("cloth", "shoes"),
        StdCategory.ELECTRONICS to listOf("electronic"),
        StdCategory.HOME_GARDEN to listOf("garden"),
        StdCategory.HOLIDAY to listOf("holiday", "hotel", "trips"),
        StdCategory.ACTIVE_SPORT to listOf("fitness"),
        StdCategory.BOOKS to listOf("books"),
        StdCategory.EDUCATION to listOf("education"),
        StdCategory.PETS to listOf("pets", "animals"),
        StdCategory.POSTAL to listOf("postal"),
        StdCategory.CULTURE_EVENTS to listOf("culture"),
        StdCategory.WELLNESS_BEAUTY to listOf("wellness", "beauty"),
        StdCategory.ALCOHOL_TOBACCO to listOf("alcohol", "tobacco"),
        StdCategory.CHARITY to listOf("charity", "donation"),
        StdCategory.HOBBIES to listOf("hobb"),
        StdCategory.LOTTERY to listOf("lottery", "gambling"),
        StdCategory.HOME_REPAIRS to listOf("repair"),
        StdCategory.TAXES to listOf("taxes"),
        StdCategory.FINES to listOf("fines"),
        StdCategory.CHARGES to listOf("charges", "fees"),
        StdCategory.WAGE to listOf("wage", "salary"),
        StdCategory.INTERESTS to listOf("dividend"),
        StdCategory.REFUNDS to listOf("refund"),
    )

    /** Related categories to use when a kind's own isn't in the user's Wallet, closest first. Only pairs that read as right. */
    private val NEAR = mapOf(
        StdCategory.RESTAURANT to listOf(StdCategory.BAR_CAFE),
        StdCategory.BAR_CAFE to listOf(StdCategory.RESTAURANT),
        StdCategory.TAXI to listOf(StdCategory.PUBLIC_TRANSPORT),
        StdCategory.LONG_DISTANCE to listOf(StdCategory.HOLIDAY, StdCategory.PUBLIC_TRANSPORT),
        StdCategory.HOLIDAY to listOf(StdCategory.LONG_DISTANCE),
        StdCategory.DRUG_STORE to listOf(StdCategory.HEALTH_CARE),
        StdCategory.HEALTH_CARE to listOf(StdCategory.DRUG_STORE),
        StdCategory.HOME_REPAIRS to listOf(StdCategory.HOME_GARDEN),
        StdCategory.PHONE to listOf(StdCategory.INTERNET),
        StdCategory.INTERNET to listOf(StdCategory.PHONE),
    )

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
