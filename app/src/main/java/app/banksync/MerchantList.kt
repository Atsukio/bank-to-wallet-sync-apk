package app.banksync

/**
 * One of Wallet's standard categories, by its default English name (as Wallet shows it).
 * The app finds the user's own category by comparing [walletName] (ignoring case and punctuation)
 * and the systemId slug, so the spelling here matters. [income] marks categories for money coming in.
 */
enum class StdCategory(val walletName: String, val income: Boolean = false) {
    GROCERIES("Groceries"),
    RESTAURANT("Restaurant, fast-food"),
    BAR_CAFE("Bar, cafe"),
    FUEL("Fuel"),
    PARKING("Parking"),
    TAXI("Taxi"),
    PUBLIC_TRANSPORT("Public transport"),
    LONG_DISTANCE("Long distance"),
    DRUG_STORE("Drug-store, chemist"),
    HEALTH_CARE("Health care, doctor"),
    PHONE("Phone, cell phone"),
    INTERNET("Internet"),
    STREAMING("TV, Streaming"),
    SOFTWARE("Software, apps, games"),
    ENERGY_UTILITIES("Energy, utilities"),
    CLOTHES("Clothes & shoes"),
    ELECTRONICS("Electronics, accessories"),
    HOME_GARDEN("Home, garden"),
    INSURANCES("Insurances"),
    HOLIDAY("Holiday, trips, hotels"),
    ACTIVE_SPORT("Active sport, fitness"),
    BOOKS("Books, audio, subscriptions"),
    EDUCATION("Education, development"),
    PETS("Pets, animals"),
    POSTAL("Postal services"),
    CULTURE_EVENTS("Culture, sport events"),
    WELLNESS_BEAUTY("Wellness, beauty"),
    WAGE("Wage, invoices", income = true),
    INTERESTS("Interests, dividends", income = true),
    REFUNDS("Refunds (tax, purchase)", income = true),
}

/**
 * A built-in list of common Malaysian merchants and strong generic words, used to guess a category
 * for a merchant the user has never been seen paying. The guess is sent as unverified, so precision
 * beats recall: when nothing matches confidently the answer is null.
 *
 * Matching rules:
 * - The payee and every keyword are lowercased; apostrophes are dropped and any other
 *   non-alphanumeric character is a separator ("Lotus's" and "LOTUS S" both become lotuss / lotus s).
 * - A keyword matches as whole tokens (a multi-word keyword as a consecutive run), so "shell" does
 *   not match "shellout" and "kfc" never matches inside a word.
 * - A keyword of 6 or more characters (separators removed) also matches inside the payee with its
 *   separators removed, so "GRAB*FOOD" and "GRABFOOD1234" match "grabfood" and "7-ELEVEN" matches
 *   "7eleven". The limit is 6, not 5, so five-letter words such as "shell" stay whole-token only.
 * - The longest keyword wins ("grabfood" over "grab"). A tie goes to the earlier entry.
 * - Entries carry their direction: expense entries only match when money goes out, income entries
 *   (salary, dividend, refund) only when it comes in.
 * - A few "blocker" entries (such as "aeon credit") win over a shorter brand and give null.
 * - Bank and e-wallet boilerplate (payment, transfer, duitnow, fpx, sdn bhd, shopee, ...) is never a
 *   keyword, and person names match nothing. Toll and RFID are left out: Wallet has no toll category.
 *
 * Station shops ("Shell Select", "Petronas Mesra") stay with Fuel: the alert rarely says which was bought.
 * Bare "apple" and "google" are left out (stores, hardware and ads share the name); only their
 * billing names ("apple com bill", "google play", ...) map to Software.
 */
object MerchantList {
    private class Entry(val tokens: List<String>, val squashed: String, val category: StdCategory?, val income: Boolean)

    private const val MIN_SQUASH = 6

    private val entries = ArrayList<Entry>()

    /** Number of keywords in the list, for tests. */
    internal val keywordCount: Int get() = entries.size

    private fun tokens(s: String): List<String> =
        s.lowercase().replace("'", "").replace("’", "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    private fun add(category: StdCategory?, vararg keywords: String) {
        for (k in keywords) {
            val t = tokens(k)
            entries += Entry(t, t.joinToString(""), category, category?.income ?: false)
        }
    }

    init {
        // Blockers first so they win ties.
        add(null, "aeon credit", "aeon bank")

        add(StdCategory.GROCERIES,
            "lotuss", "jaya grocer", "mydin", "aeon", "aeon big", "giant", "econsave", "99 speedmart", "speedmart",
            "village grocer", "cold storage", "bens independent grocer", "tf value mart", "mercato",
            "7 eleven", "7eleven", "familymart", "family mart", "kk mart", "kk super mart", "mynews", "pasar",
            "pasaraya", "grocer", "grocery", "supermarket", "hypermarket", "minimarket", "mini market",
            "grabmart", "grab mart")

        add(StdCategory.RESTAURANT,
            "mcdonalds", "kfc", "burger king", "subway", "pizza hut", "dominos", "texas chicken", "marrybrown",
            "secret recipe", "old town white coffee", "oldtown", "nandos", "wingstop", "sushi king", "sushi zanmai",
            "sushi", "pizza", "kenny rogers", "nasi kandar", "mamak", "kopitiam", "restoran",
            "restaurant", "warung", "bistro", "food court", "foodpanda",
            "grabfood", "grab food", "shopeefood", "deliveroo")

        add(StdCategory.BAR_CAFE,
            "starbucks", "zus coffee", "tealive", "chatime", "gong cha", "coffee bean",
            "cafe", "caffe", "coffee", "bakery")

        add(StdCategory.FUEL,
            "petronas", "shell", "petron", "caltex", "bhpetrol", "setel", "petrol", "stesen minyak")

        add(StdCategory.PARKING,
            "parking", "parkir", "empark", "wilson parking", "city parking", "flexi parking", "car park", "carpark")

        add(StdCategory.TAXI,
            "grab", "grabcar", "maxim", "indrive", "mytaxi", "taxi", "teksi")

        add(StdCategory.PUBLIC_TRANSPORT,
            "rapid kl", "rapidkl", "my rapid", "ktm", "ktmb", "ktm komuter", "mrt", "lrt", "monorail", "prasarana")

        add(StdCategory.LONG_DISTANCE,
            "airasia", "air asia", "malaysia airlines", "firefly", "batik air", "malindo", "singapore airlines",
            "jetstar", "easybook", "redbus", "busonlineticket", "bus online ticket")

        add(StdCategory.PHONE,
            "maxis", "celcom", "celcomdigi", "digi", "u mobile", "umobile", "hotlink", "yoodo", "tune talk", "tunetalk",
            "xox", "unifi mobile")

        add(StdCategory.INTERNET,
            "unifi", "time internet", "tm net", "tmnet", "streamyx", "broadband")

        add(StdCategory.ENERGY_UTILITIES,
            "tenaga nasional", "tnb", "syabas", "air selangor", "indah water", "iwk", "gas malaysia",
            "air kelantan")

        add(StdCategory.DRUG_STORE,
            "watsons", "guardian", "caring pharmacy", "big pharmacy", "bigpharmacy", "farmasi", "pharmacy",
            "aeon wellness", "pharmaniaga", "chemist")

        add(StdCategory.HEALTH_CARE,
            "klinik", "clinic", "hospital", "poliklinik", "medical centre", "dental", "dentist",
            "pantai hospital", "kpj", "columbia asia", "gleneagles", "sunway medical", "pathlab",
            "physiotherapy")

        add(StdCategory.ELECTRONICS,
            "senheng", "harvey norman", "machines", "samsung", "xiaomi", "huawei", "challenger")

        add(StdCategory.HOME_GARDEN,
            "ikea", "mr diy", "mrdiy", "daiso", "ace hardware", "homepro", "hardware")

        add(StdCategory.STREAMING,
            "netflix", "spotify", "disney", "hbo", "viu", "iqiyi", "youtube premium", "astro", "tonton", "apple music",
            "amazon prime")

        add(StdCategory.SOFTWARE,
            "steam", "steam games", "steampowered", "playstation", "xbox", "nintendo", "app store", "google play",
            "itunes", "apple com bill", "icloud", "chatgpt", "openai", "microsoft", "canva", "adobe",
            "google one")

        add(StdCategory.CLOTHES,
            "uniqlo", "padini", "zalora", "cotton on", "nike", "adidas", "bata", "vincci", "charles keith",
            "fashionvalet")

        add(StdCategory.BOOKS,
            "popular bookstore", "mph", "kinokuniya", "bookstore", "book store", "times bookstore")

        add(StdCategory.POSTAL,
            "pos malaysia", "pos laju", "poslaju", "j t", "jnt", "jt express", "j t express", "dhl", "fedex", "ninja van",
            "ninjavan", "flash express", "spx", "grab express", "grabexpress")

        add(StdCategory.INSURANCES,
            "insurance", "insurans", "takaful", "prudential", "allianz", "great eastern", "aia", "etiqa", "zurich",
            "manulife", "axa", "tokio marine", "fwd", "assurance")

        add(StdCategory.HOLIDAY,
            "hotel", "hotels", "resort", "agoda", "booking com", "bookingcom", "traveloka", "airbnb", "expedia", "trip com",
            "klook", "homestay")

        add(StdCategory.ACTIVE_SPORT,
            "gym", "fitness", "anytime fitness", "celebrity fitness", "fitness first", "yoga",
            "futsal", "badminton", "swimming")

        add(StdCategory.CULTURE_EVENTS,
            "gsc", "tgv", "mbo cinemas", "cinema", "cinemas", "ticket2u", "bookmyshow", "concert")

        add(StdCategory.EDUCATION,
            "tuition", "tuisyen", "university", "universiti", "kolej", "college", "school", "sekolah",
            "coursera", "udemy")

        add(StdCategory.PETS,
            "pet shop", "petshop", "pet lovers", "pet lovers centre", "veterinary")

        add(StdCategory.WELLNESS_BEAUTY,
            "salon", "barber", "barbershop", "hair salon", "sephora", "the body shop", "bodyshop", "massage",
            "beauty")

        add(StdCategory.WAGE, "salary", "gaji", "payroll", "wages")
        add(StdCategory.INTERESTS, "interest", "dividend", "dividen", "hibah")
        add(StdCategory.REFUNDS, "refund", "refunded", "tax refund")
    }

    /**
     * The standard category for [payee] (the merchant or payee name from the alert), or null when
     * nothing in the list matches confidently. [income] is true when money comes in.
     */
    fun match(payee: String, income: Boolean): StdCategory? {
        val t = tokens(payee)
        if (t.isEmpty()) return null
        val squashed = t.joinToString("")
        var best: Entry? = null
        for (e in entries) {
            if (e.income != income && e.category != null) continue
            if (e.category == null && income) continue
            if (e.squashed.isEmpty()) continue
            if (best != null && e.squashed.length <= best.squashed.length) continue
            if (hasRun(t, e.tokens) || (e.squashed.length >= MIN_SQUASH && squashed.contains(e.squashed))) best = e
        }
        return best?.category
    }

    private fun hasRun(payee: List<String>, run: List<String>): Boolean {
        if (run.size > payee.size) return false
        for (i in 0..payee.size - run.size) {
            var ok = true
            for (j in run.indices) if (payee[i + j] != run[j]) { ok = false; break }
            if (ok) return true
        }
        return false
    }
}
