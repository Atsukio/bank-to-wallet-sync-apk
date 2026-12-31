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
    VEHICLE_MAINTENANCE("Vehicle maintenance"),
    STATIONERY("Stationery, tools"),
    JEWELS("Jewels, accessories"),
    KIDS("Kids"),
    GIFTS_JOY("Gifts, joy"),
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
 * A built-in list of common Malaysian merchants and generic business-type words, used to guess a
 * category for a merchant the user has never been seen paying. The guess is sent as unverified, so
 * precision beats recall: when nothing matches confidently the answer is null.
 *
 * Two tiers:
 * - Brands: specific merchants (Shell, Mydin, ...) and the blockers.
 * - Hints: generic words that suggest the kind of business (nasi, bengkel, dobi, jewel, ...).
 * A brand match always beats a hint match, whatever their lengths ("MYDIN BAKERY" is Groceries); within
 * a tier the longest keyword wins and a tie goes to the earlier entry.
 *
 * Matching rules:
 * - The payee and every keyword are lowercased; apostrophes are dropped and any other
 *   non-alphanumeric character is a separator ("Lotus's" and "LOTUS S" both become lotuss / lotus s).
 * - A keyword matches as whole tokens (a multi-word keyword as a consecutive run), so "shell" does
 *   not match "shellout" and "kfc" never matches inside a word.
 * - A brand of 6 or more characters (separators removed) also matches inside the payee with its
 *   separators removed, so "GRAB*FOOD" and "GRABFOOD1234" match "grabfood" and "7-ELEVEN" matches
 *   "7eleven". The limit is 6, not 5, so five-letter words such as "shell" stay whole-token only.
 * - Hints are whole tokens only, with two explicit exceptions per entry: a stem (5+ letters, one word)
 *   also matches as the start of a token ("veterinar" matches "veterinary", "jewel" matches
 *   "jewellers"; never in the middle or end of a word), and some joinable hints ("parking", "pharmacy") get the
 *   brand-style separator-free match. Words that are common in personal names ("mee", "bunga") are only
 *   listed inside phrases ("pan mee", "kedai bunga").
 * - Entries carry their direction: expense entries only match when money goes out, income entries
 *   (salary, dividend, refund) only when it comes in.
 * - A few "blocker" entries (such as "aeon credit") are brands that win and give null.
 * - Bank and e-wallet boilerplate (payment, transfer, duitnow, fpx, sdn bhd, shopee, ...) is never a
 *   keyword, and person names match nothing. Toll and RFID are left out: Wallet has no toll category.
 *   Ambiguous words (mas, inn, bar, pub, star, jaya, maju, global, pasar, motor, food) are left out too.
 *
 * Station shops ("Shell Select", "Petronas Mesra") stay with Fuel: the alert rarely says which was bought.
 * Bare "apple" and "google" are left out (stores, hardware and ads share the name); only their
 * billing names ("apple com bill", "google play", ...) map to Software.
 */
object MerchantList {
    private enum class Tier { BRAND, HINT }

    /** WORDS: whole tokens only. JOINED: also inside the separator-free payee (6+ chars). STEM: token prefix. */
    private enum class Mode { WORDS, JOINED, STEM }

    private class Entry(
        val tokens: List<String>, val squashed: String, val category: StdCategory?, val income: Boolean,
        val tier: Tier, val mode: Mode,
    )

    private const val MIN_SQUASH = 6
    private const val MIN_STEM = 5

    private val entries = ArrayList<Entry>()

    /** Number of keywords in the list, for tests. */
    internal val keywordCount: Int get() = entries.size
    internal val brandCount: Int get() = entries.count { it.tier == Tier.BRAND }
    internal val hintCount: Int get() = entries.count { it.tier == Tier.HINT }

    private fun tokens(s: String): List<String> =
        s.lowercase().replace("'", "").replace("’", "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    private fun add(tier: Tier, mode: Mode, category: StdCategory?, keywords: Array<out String>) {
        for (k in keywords) {
            val t = tokens(k)
            val squashed = t.joinToString("")
            if (mode == Mode.STEM) require(t.size == 1 && squashed.length >= MIN_STEM) { "bad stem: $k" }
            if (mode == Mode.JOINED && tier == Tier.HINT) require(squashed.length >= MIN_SQUASH) { "bad joinable hint: $k" }
            entries += Entry(t, squashed, category, category?.income ?: false, tier, mode)
        }
    }

    /** A specific merchant (or a blocker when [category] is null). */
    private fun brand(category: StdCategory?, vararg keywords: String) = add(Tier.BRAND, Mode.JOINED, category, keywords)

    /** A generic type word, whole tokens only. */
    private fun hint(category: StdCategory, vararg keywords: String) = add(Tier.HINT, Mode.WORDS, category, keywords)

    /** A generic word of 6+ letters that may also be glued to other text ("SAMPLEPARKING01"). */
    private fun hintJoined(category: StdCategory, vararg keywords: String) = add(Tier.HINT, Mode.JOINED, category, keywords)

    /** A generic word stem of 5+ letters that also matches as the start of a word. */
    private fun hintStem(category: StdCategory, vararg keywords: String) = add(Tier.HINT, Mode.STEM, category, keywords)

    init {
        // Blockers first so they win ties.
        brand(null, "aeon credit", "aeon bank")

        // ---- Brands ----
        brand(StdCategory.GROCERIES,
            "lotuss", "jaya grocer", "mydin", "aeon", "aeon big", "giant", "econsave", "99 speedmart", "speedmart",
            "village grocer", "cold storage", "bens independent grocer", "tf value mart", "mercato",
            "7 eleven", "7eleven", "familymart", "family mart", "kk mart", "kk super mart", "mynews",
            "grabmart", "grab mart")

        brand(StdCategory.RESTAURANT,
            "mcdonalds", "kfc", "burger king", "subway", "pizza hut", "dominos", "texas chicken", "marrybrown",
            "secret recipe", "old town white coffee", "oldtown", "nandos", "wingstop", "sushi king", "sushi zanmai",
            "kenny rogers", "foodpanda", "grabfood", "grab food", "shopeefood", "deliveroo")

        brand(StdCategory.BAR_CAFE,
            "starbucks", "zus coffee", "tealive", "chatime", "gong cha", "coffee bean")

        brand(StdCategory.FUEL, "petronas", "shell", "petron", "caltex", "bhpetrol", "setel")

        brand(StdCategory.PARKING, "empark", "wilson parking", "city parking", "flexi parking")

        brand(StdCategory.TAXI, "grab", "grabcar", "maxim", "indrive", "mytaxi")

        brand(StdCategory.PUBLIC_TRANSPORT,
            "rapid kl", "rapidkl", "my rapid", "ktm", "ktmb", "ktm komuter", "mrt", "lrt", "monorail", "prasarana")

        brand(StdCategory.LONG_DISTANCE,
            "airasia", "air asia", "malaysia airlines", "firefly", "batik air", "malindo", "singapore airlines",
            "jetstar", "easybook", "redbus", "busonlineticket", "bus online ticket")

        brand(StdCategory.PHONE,
            "maxis", "celcom", "celcomdigi", "digi", "u mobile", "umobile", "hotlink", "yoodo", "tune talk", "tunetalk",
            "xox", "unifi mobile")

        brand(StdCategory.INTERNET, "unifi", "time internet", "tm net", "tmnet", "streamyx")

        brand(StdCategory.ENERGY_UTILITIES,
            "tenaga nasional", "tnb", "syabas", "air selangor", "indah water", "iwk", "gas malaysia",
            "air kelantan")

        brand(StdCategory.DRUG_STORE,
            "watsons", "guardian", "caring pharmacy", "big pharmacy", "bigpharmacy", "aeon wellness", "pharmaniaga")

        brand(StdCategory.HEALTH_CARE,
            "pantai hospital", "kpj", "columbia asia", "gleneagles", "sunway medical", "pathlab")

        brand(StdCategory.ELECTRONICS, "senheng", "harvey norman", "samsung", "xiaomi", "huawei", "challenger")

        brand(StdCategory.HOME_GARDEN, "ikea", "mr diy", "mrdiy", "daiso", "ace hardware", "homepro")

        brand(StdCategory.STREAMING,
            "netflix", "spotify", "disney", "hbo", "viu", "iqiyi", "youtube premium", "astro", "tonton", "apple music",
            "amazon prime")

        brand(StdCategory.SOFTWARE,
            "steam", "steam games", "steampowered", "playstation", "xbox", "nintendo", "app store", "google play",
            "itunes", "apple com bill", "icloud", "chatgpt", "openai", "microsoft", "canva", "adobe",
            "google one")

        brand(StdCategory.CLOTHES,
            "uniqlo", "padini", "zalora", "cotton on", "nike", "adidas", "bata", "vincci", "charles keith",
            "fashionvalet")

        brand(StdCategory.BOOKS, "popular bookstore", "mph", "kinokuniya", "times bookstore")

        brand(StdCategory.POSTAL,
            "pos malaysia", "pos laju", "poslaju", "jnt", "jt express", "j t express", "dhl", "fedex", "ninja van",
            "ninjavan", "flash express", "spx", "grab express", "grabexpress")

        brand(StdCategory.INSURANCES,
            "prudential", "allianz", "great eastern", "aia", "etiqa", "zurich", "manulife", "axa", "tokio marine", "fwd")

        brand(StdCategory.HOLIDAY,
            "agoda", "booking com", "bookingcom", "traveloka", "airbnb", "expedia", "trip com", "klook")

        brand(StdCategory.ACTIVE_SPORT, "anytime fitness", "celebrity fitness", "fitness first")

        brand(StdCategory.CULTURE_EVENTS, "gsc", "tgv", "mbo cinemas", "ticket2u", "bookmyshow")

        brand(StdCategory.EDUCATION, "coursera", "udemy")

        brand(StdCategory.PETS, "pet lovers", "pet lovers centre")

        brand(StdCategory.WELLNESS_BEAUTY, "sephora", "the body shop", "bodyshop")

        // ---- Hints: food and drink ----
        hint(StdCategory.GROCERIES,
            "grocer", "grocery", "mini market", "minimart",
            "kedai runcit", "runcit", "borong", "sayur", "buah", "butcher", "daging", "provision", "provisions", "sundry",
            "wet market")

        hintJoined(StdCategory.GROCERIES, "supermarket", "hypermarket", "minimarket", "pasaraya")

        hintJoined(StdCategory.RESTAURANT, "restoran", "restaurant", "kopitiam")
        hint(StdCategory.RESTAURANT,
            "restaurants", "warung", "bistro", "food court", "mamak", "nasi kandar",
            "sushi", "pizza", "burger", "nasi", "kedai makan", "gerai makan", "canteen", "kantin", "buffet", "bufet",
            "catering", "katering", "seafood", "steamboat", "hotpot", "hot pot", "mookata", "shabu", "ramen", "noodle",
            "noodles", "laksa", "satay", "sate", "kebab", "bbq", "dim sum", "tomyam", "tom yam", "claypot", "clay pot",
            "ayam", "bak kut teh", "kuey teow", "pan mee", "curry mee", "hokkien mee", "wantan mee", "wan tan mee",
            "mee goreng", "mee rebus", "mee hoon", "loh mee", "roti canai")

        hint(StdCategory.BAR_CAFE,
            "cafe", "caffe", "kafe", "coffee", "bakery", "kopi", "roti", "kek", "cake", "cakes", "dessert", "ice cream",
            "gelato", "boba", "bubble tea", "juice", "smoothie", "cendol")

        // ---- Hints: transport and vehicle ----
        hint(StdCategory.FUEL, "petrol", "stesen minyak")
        hintJoined(StdCategory.PARKING, "parking", "carpark")
        hint(StdCategory.PARKING, "parkir", "car park")
        hint(StdCategory.TAXI, "taxi", "teksi")
        hintJoined(StdCategory.VEHICLE_MAINTENANCE, "bengkel")
        hint(StdCategory.VEHICLE_MAINTENANCE,
            "tyre", "tyres", "tire", "tires", "tayar", "auto workshop", "car workshop", "car wash", "carwash", "auto parts",
            "autoparts", "car care")
        hint(StdCategory.INTERNET, "broadband")

        // ---- Hints: health ----
        // Often glued to the branch or cut short in card alerts ("SAMPLEPHARMACY", "SAMPLE PHARMAC").
        hintJoined(StdCategory.DRUG_STORE, "farmasi", "pharmacy")
        hintStem(StdCategory.DRUG_STORE, "pharmac")
        hint(StdCategory.DRUG_STORE, "kedai ubat")
        hint(StdCategory.HEALTH_CARE,
            "clinics", "hospital", "poliklinik", "medical centre", "medical", "dental", "dentist",
            "optical", "sinseh")
        hintJoined(StdCategory.HEALTH_CARE, "klinik", "clinic")
        hintStem(StdCategory.HEALTH_CARE, "optic", "optomet", "physio", "chiropract")
        hint(StdCategory.PETS, "pet shop", "petshop")
        hintStem(StdCategory.PETS, "veterinar")

        // ---- Hints: shopping ----
        hint(StdCategory.HOME_GARDEN,
            "hardware", "dobi", "laundry", "laundrette", "laundromat", "furniture", "perabot", "perabut", "mattress",
            "tilam", "curtain", "langsir", "carpet")
        hint(StdCategory.STATIONERY, "printing", "percetakan", "photostat", "photocopy")
        hintStem(StdCategory.STATIONERY, "stationer")
        hint(StdCategory.BOOKS, "bookstore", "book store", "bookshop", "kedai buku")
        hint(StdCategory.CLOTHES,
            "boutique", "butik", "fashion", "tailors", "baju", "tudung", "kasut", "shoes", "footwear", "apparel",
            "clothing", "menswear", "womenswear")
        hintStem(StdCategory.CLOTHES, "tailor")
        hint(StdCategory.JEWELS, "emas", "gold smith")
        hintStem(StdCategory.JEWELS, "jewel", "goldsmith")
        hint(StdCategory.KIDS, "toys", "toy", "baby", "kids", "mainan")
        hint(StdCategory.GIFTS_JOY,
            "florist", "florists", "flower", "flowers", "floral", "kedai bunga", "gift shop", "gifts", "souvenir",
            "souvenirs")

        // ---- Hints: services, travel, leisure ----
        hint(StdCategory.INSURANCES, "insurance", "insurans", "takaful", "assurance")
        hint(StdCategory.HOLIDAY,
            "hotel", "hotels", "resort", "homestay", "travel", "travels", "tour", "tours", "hostel", "guesthouse",
            "guest house", "chalet", "motel", "holiday", "holidays")
        hint(StdCategory.ACTIVE_SPORT,
            "gym", "fitness", "yoga", "futsal", "badminton", "swimming", "pilates", "crossfit", "taekwondo", "karate",
            "zumba", "golf", "pickleball")
        hint(StdCategory.CULTURE_EVENTS, "cinema", "cinemas", "concert")
        hint(StdCategory.EDUCATION,
            "tuition", "tution", "tuisyen", "university", "universiti", "kolej", "college", "school", "sekolah",
            "academy", "akademi", "tadika", "kindergarten", "madrasah", "tahfiz", "tutor")
        hint(StdCategory.WELLNESS_BEAUTY,
            "salon", "saloon", "barber", "barbershop", "hair salon", "hair", "spa", "nail", "nails", "massage", "urut",
            "reflexology", "beauty", "facial", "aesthetic", "aesthetics", "cosmetics", "makeup", "skincare")

        // ---- Hints: money coming in ----
        hint(StdCategory.WAGE, "salary", "gaji", "payroll", "wages")
        hint(StdCategory.INTERESTS, "interest", "dividend", "dividen", "hibah")
        hint(StdCategory.REFUNDS, "refund", "refunded", "tax refund")
    }

    /**
     * The standard category for [payee] (the merchant or payee name from the alert), or null when
     * nothing in the list matches confidently. [income] is true when money comes in. A brand match
     * (or blocker) wins over any hint; within a tier the longest keyword wins.
     */
    fun match(payee: String, income: Boolean): StdCategory? {
        val t = tokens(payee)
        if (t.isEmpty()) return null
        val squashed = t.joinToString("")
        var brand: Entry? = null
        var hint: Entry? = null
        for (e in entries) {
            if (e.income != income && e.category != null) continue
            if (e.category == null && income) continue
            if (e.squashed.isEmpty()) continue
            val best = if (e.tier == Tier.BRAND) brand else hint
            if (best != null && e.squashed.length <= best.squashed.length) continue
            if (!hits(e, t, squashed)) continue
            if (e.tier == Tier.BRAND) brand = e else hint = e
        }
        return (brand ?: hint)?.category
    }

    private fun hits(e: Entry, payee: List<String>, squashed: String): Boolean = when (e.mode) {
        Mode.WORDS -> hasRun(payee, e.tokens)
        Mode.JOINED -> hasRun(payee, e.tokens) || (e.squashed.length >= MIN_SQUASH && squashed.contains(e.squashed))
        Mode.STEM -> payee.any { it.startsWith(e.squashed) }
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
