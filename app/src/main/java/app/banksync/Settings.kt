package app.banksync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Settings(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Wallet API token, AES-GCM encrypted with a non-exportable Keystore key. */
    var token: String
        get() = decrypt(p.getString("token", null)).orEmpty()
        set(v) = p.edit().putString("token", if (v.isEmpty()) null else encrypt(v)).putBoolean("tokenVerified", false).apply()

    /** True once "Check connection" has passed for the saved token; any change of token clears it. */
    var tokenVerified: Boolean
        get() = p.getBoolean("tokenVerified", false) && token.isNotEmpty()
        set(v) = p.edit().putBoolean("tokenVerified", v).apply()

    /** Comma-separated; notifications containing any of these are skipped (OTPs etc). */
    var ignoreWords: String
        get() = p.getString("ignoreWords", "otp,verification code,one-time,passcode").orEmpty()
        set(v) = p.edit().putString("ignoreWords", v).apply()

    /** Drop bank notifications that aren't transactions (login notices, ads, reminders); see [Parser.isNotice]. */
    var skipNotices: Boolean
        get() = p.getBoolean("skipNotices", true)
        set(v) = p.edit().putBoolean("skipNotices", v).apply()

    var paused: Boolean
        get() = p.getBoolean("paused", false)
        set(v) = p.edit().putBoolean("paused", v).apply()

    /** When off, a failed upload is marked failed immediately and waits for a manual retry. */
    var autoRetry: Boolean
        get() = p.getBoolean("autoRetry", true)
        set(v) = p.edit().putBoolean("autoRetry", v).apply()

    var maxAttempts: Int
        get() = p.getInt("maxAttempts", 10)
        set(v) = p.edit().putInt("maxAttempts", v.coerceIn(1, 100)).apply()

    var wifiOnly: Boolean
        get() = p.getBoolean("wifiOnly", false)
        set(v) = p.edit().putBoolean("wifiOnly", v).apply()

    /** Wait this long before uploading so bursts of notifications go out as one request; 0 sends straight away. */
    var batchDelayMin: Int
        get() = p.getInt("batchDelayMin", 2)
        set(v) = p.edit().putInt("batchDelayMin", v.coerceIn(0, 120)).apply()

    var includeNote: Boolean
        get() = p.getBoolean("includeNote", true)
        set(v) = p.edit().putBoolean("includeNote", v).apply()

    /** Hide payees, amounts and categories in the home screen's recent activity, like a bank app's balance eye. */
    var hideDetails: Boolean
        get() = p.getBoolean("hideDetails", false)
        set(v) = p.edit().putBoolean("hideDetails", v).apply()

    /** Android 12+: take the app's colours from the wallpaper (Material You) instead of its own teal. */
    var wallpaperColors: Boolean
        get() = p.getBoolean("wallpaperColors", true)
        set(v) = p.edit().putBoolean("wallpaperColors", v).apply()

    /** Mark new records "uncleared" in Wallet so they stand out for review. */
    var markUncleared: Boolean
        get() = p.getBoolean("markUncleared", false)
        set(v) = p.edit().putBoolean("markUncleared", v).apply()

    var keepDays: Int
        get() = p.getInt("keepDays", 7)
        set(v) = p.edit().putInt("keepDays", v.coerceIn(1, 365)).apply()

    /** How far back "scan for missed alerts" looks (capped by [keepDays], see [CatchUp.cutoff]). */
    var catchUpHours: Int
        get() = p.getInt("catchUpHours", 24)
        set(v) = p.edit().putInt("catchUpHours", v.coerceIn(1, 168)).apply()

    /** When the first bank app was added: alerts from before this are never imported by a scan. */
    var catchUpSince: Long
        get() = p.getLong("catchUpSince", 0L)
        set(v) = p.edit().putLong("catchUpSince", v).apply()


    /** Hold every captured transaction until the user approves it. */
    var reviewMode: Boolean
        get() = p.getBoolean("reviewMode", false)
        set(v) = p.edit().putBoolean("reviewMode", v).apply()

    /** Post a notification when an alert couldn't be read, a token is rejected or records could not be sent. */
    var alertsOn: Boolean
        get() = p.getBoolean("alertsOn", true)
        set(v) = p.edit().putBoolean("alertsOn", v).apply()

    /** A quiet notification for each transaction captured, so the user knows it was picked up. */
    var capturedOn: Boolean
        get() = p.getBoolean("capturedOn", true)
        set(v) = p.edit().putBoolean("capturedOn", v).apply()

    /** Hold a transaction no category could be picked for, like [reviewMode] does for every one. */
    var askNoCategory: Boolean
        get() = p.getBoolean("askNoCategory", false)
        set(v) = p.edit().putBoolean("askNoCategory", v).apply()

    /** Guess a category for a merchant nothing else knows ([CategoryGuess]), as Wallet's own app does. */
    var guessCategories: Boolean
        get() = p.getBoolean("guessCategories", true)
        set(v) = p.edit().putBoolean("guessCategories", v).apply()

    /** The Wallet label a guessed category is sent with, so it can be found and checked there; "" for none. */
    var guessLabelId: String
        get() = p.getString("guessLabelId", "").orEmpty()
        set(v) = p.edit().putString("guessLabelId", v).apply()

    /**
     * The last thing Wallet said against the guess label (creating it, sending with it, taking it off), for
     * Settings to show until the user picks a label again; "" when nothing went wrong. No record details.
     */
    var guessLabelProblem: String
        get() = p.getString("guessLabelProblem", "").orEmpty()
        set(v) = p.edit().putString("guessLabelProblem", v).apply()

    /** Whether the user chose the guess label (or none) themselves, so the sheet stops pointing to the setting. */
    var guessLabelChosen: Boolean
        get() = p.getBoolean("guessLabelChosen", false)
        set(v) = p.edit().putBoolean("guessLabelChosen", v).apply()

    /**
     * Wallet's ids of records sent with a guessed category the user hasn't confirmed or changed, newest last,
     * up to [MAX_GUESSED]. Kept after the rows leave this phone, so history never learns from a guess.
     */
    fun guessedIds(): List<String> = p.getString("guessedIds", "").orEmpty().split(',').filter { it.isNotEmpty() }

    fun addGuessed(id: String) = saveGuessed((guessedIds() - id + id).takeLast(MAX_GUESSED))

    fun dropGuessed(ids: Collection<String>) {
        if (ids.isNotEmpty()) saveGuessed(guessedIds() - ids.toSet())
    }

    private fun saveGuessed(list: List<String>) = p.edit().putString("guessedIds", list.joinToString(",")).apply()

    /** [guessLabelId]'s name, for Settings to show without going online. */
    var guessLabelName: String
        get() = p.getString("guessLabelName", "").orEmpty()
        set(v) = p.edit().putString("guessLabelName", v).apply()

    /** Drop Touch 'n Go Cash in alerts. Set by choice when no GO+ account is linked, and can be turned off later. */
    var cashInIgnored: Boolean
        get() = p.getBoolean("cashInIgnored", false)
        set(v) = p.edit().putBoolean("cashInIgnored", v).apply()

    /** Drop SPayLater alerts. Set by choice when no SPayLater account is linked, and can be turned off later. */
    var spayLaterIgnored: Boolean
        get() = p.getBoolean("spayLaterIgnored", false)
        set(v) = p.edit().putBoolean("spayLaterIgnored", v).apply()

    /**
     * (posted time, amount) of SPayLater payments dropped in the last hour because they're ignored, so Shopee's
     * "Payment" activity repeating one isn't sent instead. Not exported: it's only good for an hour.
     */
    var ignoredSpayLater: List<Pair<Long, Double>>
        get() = p.getString("ignoredSpayLater", "").orEmpty().split(",").mapNotNull { e ->
            val (t, a) = e.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
            (t.toLongOrNull() ?: return@mapNotNull null) to (a.toDoubleOrNull() ?: return@mapNotNull null)
        }
        set(v) = p.edit().putString("ignoredSpayLater", v.joinToString(",") { "${it.first}:${it.second}" }).apply()

    /** Clear Shopee's Money+ notifications (bonus, earnings) from the shade once read; see [MoneyPlus]. */
    var dismissMoneyPlus: Boolean
        get() = p.getBoolean("dismissMoneyPlus", false)
        set(v) = p.edit().putBoolean("dismissMoneyPlus", v).apply()

    /** Hold an alert that matches a planned payment in Wallet instead of sending it; see [Planned]. */
    var plannedPayments: Boolean
        get() = p.getBoolean("plannedPayments", true)
        set(v) = p.edit().putBoolean("plannedPayments", v).apply()

    /** An evening notification with the day's totals; see [Summary]. */
    var dailySummary: Boolean
        get() = p.getBoolean("dailySummary", false)
        set(v) = p.edit().putBoolean("dailySummary", v).apply()

    var appLock: Boolean
        get() = p.getBoolean("appLock", false)
        set(v) = p.edit().putBoolean("appLock", v).apply()

    /** Set when Wallet rejects the token (401/403); cleared by the next successful upload. */
    var authError: Boolean
        get() = p.getBoolean("authError", false)
        set(v) = p.edit().putBoolean("authError", v).apply()

    /** When the queued upload job is due, so a hold knows how much of the delay was left. Not exported. */
    var uploadDueAt: Long
        get() = p.getLong("uploadDueAt", 0)
        set(v) = p.edit().putLong("uploadDueAt", v).apply()

    /** Uploads wait until this time while a record's actions are open ([Uploader.hold]); 0 when not held. Not exported. */
    var holdUntil: Long
        get() = p.getLong("holdUntil", 0)
        set(v) = p.edit().putLong("holdUntil", v).apply()

    /** What was left of the upload delay when the hold began, so the countdown carries on from there. */
    var holdLeftMs: Long
        get() = p.getLong("holdLeftMs", 0)
        set(v) = p.edit().putLong("holdLeftMs", v).apply()

    /** The unrestricted-battery prompt is shown once; the status card and button stay available. */
    var batteryAsked: Boolean
        get() = p.getBoolean("batteryAsked", false)
        set(v) = p.edit().putBoolean("batteryAsked", v).apply()

    var notificationsAsked: Boolean
        get() = p.getBoolean("notificationsAsked", false)
        set(v) = p.edit().putBoolean("notificationsAsked", v).apply()

    /** The setup guide step the user reached, so reopening it carries on from there. */
    var onboardingStep: Int
        get() = p.getInt("onboardingStep", 0)
        set(v) = p.edit().putInt("onboardingStep", v).apply()

    /** The newest `versionCode` whose "What's new" has been shown. Not exported: it's about this install. */
    var seenVersion: Int
        get() = p.getInt("seenVersion", 0)
        set(v) = p.edit().putInt("seenVersion", v).apply()

    var onboardingDone: Boolean
        get() = p.getBoolean("onboardingDone", false)
        set(v) = p.edit().putBoolean("onboardingDone", v).apply()

    // --- Bank app rules ---------------------------------------------------------------------

    /** Only packages that have a rule are ever inspected. */
    fun rules(): List<Rule> = cache().first

    fun rulesFor(pkg: String): List<Rule>? = cache().second[pkg]

    fun addRule(rule: Rule) {
        if (rules().isEmpty()) catchUpSince = System.currentTimeMillis()
        // A GO+ rule is kept apart from the app's ordinary ones, whatever its (unused) match says.
        val kind = GoPlus.isGoPlus(rule)
        val kept = rules().filterNot { it.pkg == rule.pkg && GoPlus.isGoPlus(it) == kind && (kind || it.match.equals(rule.match, ignoreCase = true)) }
        // A new default takes over from the app's old one.
        saveRules(kept.map { if (rule.isDefault && it.pkg == rule.pkg) it.copy(isDefault = false) else it } + rule)
    }

    /** Makes the app's ordinary rule for [accountId] its default, or clears the default when null. */
    fun setDefault(pkg: String, accountId: String?) =
        saveRules(rules().map {
            if (it.pkg != pkg || GoPlus.isGoPlus(it)) it else it.copy(isDefault = it.accountId == accountId)
        })

    fun removeRule(rule: Rule) = saveRules(rules() - rule)

    /**
     * Undo for [removeRule]: puts [rule] back at [index]. It comes back as an ordinary account if its app
     * has another default by now, and not at all if an account like it was linked again meanwhile.
     */
    fun restoreRule(rule: Rule, index: Int) {
        val list = rules()
        if (list.any { it.pkg == rule.pkg && it.accountId == rule.accountId && it.match.equals(rule.match, ignoreCase = true) }) return
        val back = if (rule.isDefault && list.any { it.pkg == rule.pkg && it.isDefault }) rule.copy(isDefault = false) else rule
        saveRules(list.toMutableList().apply { add(index.coerceIn(0, size), back) })
    }

    /** Wallet account names by id, for transfers to accounts no bank app is linked to. A cache, so not exported. */
    fun accountName(id: String): String? =
        runCatching { JSONObject(p.getString("accountNames", "{}")!!).optString(id) }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun rememberAccountNames(accounts: List<WalletApi.Account>) {
        val names = runCatching { JSONObject(p.getString("accountNames", "{}")!!) }.getOrDefault(JSONObject())
        accounts.forEach { names.put(it.id, it.name) }
        p.edit().putString("accountNames", names.toString()).apply()
    }

    private fun saveRules(list: List<Rule>) {
        p.edit().putString("rules", rulesToJson(list).toString()).apply()
        cached = null
    }

    private fun cache(): Pair<List<Rule>, Map<String, List<Rule>>> = cached ?: run {
        val list = try {
            rulesFromJson(JSONArray(p.getString("rules", "[]")))
        } catch (e: Exception) {
            emptyList()
        }
        (list to list.groupBy { it.pkg }).also { cached = it }
    }

    // --- Category rules ---------------------------------------------------------------------

    fun categoryRules(): List<CategoryRule> = try {
        categoryRulesFromJson(JSONArray(p.getString("categoryRules", "[]")))
    } catch (e: Exception) {
        emptyList()
    }

    fun addCategoryRule(rule: CategoryRule) =
        saveCategoryRules(categoryRules().filterNot { it.contains.equals(rule.contains, ignoreCase = true) } + rule)

    fun removeCategoryRule(rule: CategoryRule) = saveCategoryRules(categoryRules() - rule)

    /** Undo for [removeCategoryRule]: puts [rule] back at [index], unless a rule for the same words was added meanwhile. */
    fun restoreCategoryRule(rule: CategoryRule, index: Int) {
        val list = categoryRules()
        if (list.any { it.contains.equals(rule.contains, ignoreCase = true) }) return
        saveCategoryRules(list.toMutableList().apply { add(index.coerceIn(0, size), rule) })
    }

    private fun saveCategoryRules(list: List<CategoryRule>) {
        p.edit().putString("categoryRules", categoryRulesToJson(list).toString()).apply()
    }

    // --- Categories Wallet refuses ------------------------------------------------------------

    /**
     * Categories Wallet won't put on a normal record (its Transfer category), learned from its errors.
     * Never picked or offered again. Learned, not chosen, so not part of the settings export.
     */
    fun refusedCategories(): Set<String> = p.getStringSet("refusedCategories", null).orEmpty()

    fun refuseCategory(id: String) {
        p.edit().putStringSet("refusedCategories", refusedCategories() + id).apply()
    }

    // --- Remembered category choices ---------------------------------------------------------

    /** Merchant key ([Merchant.memoryKey]) → (category id, name) the user picked by hand. */
    fun categoryMemory(): Map<String, Pair<String, String>> = try {
        memoryFromJson(JSONObject(p.getString("categoryMemory", null) ?: "{}"))
    } catch (e: Exception) {
        emptyMap()
    }

    /** Remembers [id] for [payee]'s merchant; no-op when the payee is too vague to remember by. */
    fun rememberCategory(payee: String?, id: String, name: String) {
        val key = payee?.let { Merchant.memoryKey(it) }.orEmpty()
        if (key.isEmpty()) return
        saveMemory(categoryMemory() + (key to (id to name)))
    }

    fun forgetCategories() = saveMemory(emptyMap())

    private fun saveMemory(map: Map<String, Pair<String, String>>) {
        p.edit().putString("categoryMemory", memoryToJson(map).toString()).apply()
    }

    private fun memoryToJson(map: Map<String, Pair<String, String>>) = JSONObject().also { o ->
        map.forEach { (k, v) -> o.put(k, JSONObject().put("id", v.first).put("name", v.second)) }
    }

    private fun memoryFromJson(o: JSONObject): Map<String, Pair<String, String>> =
        o.keys().asSequence().associateWith { o.getJSONObject(it).let { v -> v.getString("id") to v.optString("name") } }

    // --- Export / import (never includes the token) -----------------------------------------

    fun exportJson(): String = JSONObject()
        .put("version", 1)
        .put("rules", rulesToJson(rules()))
        .put("categoryRules", categoryRulesToJson(categoryRules()))
        .put("categoryMemory", memoryToJson(categoryMemory()))
        .put(
            "settings",
            JSONObject()
                .put("ignoreWords", ignoreWords).put("skipNotices", skipNotices).put("autoRetry", autoRetry).put("maxAttempts", maxAttempts)
                .put("wifiOnly", wifiOnly).put("batchDelayMin", batchDelayMin).put("includeNote", includeNote)
                .put("markUncleared", markUncleared).put("keepDays", keepDays).put("reviewMode", reviewMode)
                .put("catchUpHours", catchUpHours)
                .put("alertsOn", alertsOn).put("capturedOn", capturedOn).put("askNoCategory", askNoCategory)
                .put("dailySummary", dailySummary).put("appLock", appLock)
                .put("hideDetails", hideDetails).put("wallpaperColors", wallpaperColors).put("cashInIgnored", cashInIgnored)
                .put("dismissMoneyPlus", dismissMoneyPlus).put("spayLaterIgnored", spayLaterIgnored)
                .put("plannedPayments", plannedPayments)
                .put("guessCategories", guessCategories).put("guessLabelId", guessLabelId).put("guessLabelName", guessLabelName)
                .put("guessLabelChosen", guessLabelChosen)
        )
        .toString(2)

    /** Throws if the text isn't a settings export; nothing is changed in that case. */
    fun importJson(text: String) {
        val root = JSONObject(text)
        val rules = rulesFromJson(root.getJSONArray("rules"))
        val cats = categoryRulesFromJson(root.optJSONArray("categoryRules") ?: JSONArray())
        val memory = root.optJSONObject("categoryMemory")?.let { memoryFromJson(it) }
        val s = root.optJSONObject("settings") ?: JSONObject()
        if (rules().isEmpty() && rules.isNotEmpty()) catchUpSince = System.currentTimeMillis()
        saveRules(rules)
        saveCategoryRules(cats)
        memory?.let { saveMemory(it) }
        catchUpHours = s.optInt("catchUpHours", catchUpHours)
        ignoreWords = s.optString("ignoreWords", ignoreWords)
        skipNotices = s.optBoolean("skipNotices", skipNotices)
        autoRetry = s.optBoolean("autoRetry", autoRetry)
        maxAttempts = s.optInt("maxAttempts", maxAttempts)
        wifiOnly = s.optBoolean("wifiOnly", wifiOnly)
        batchDelayMin = s.optInt("batchDelayMin", batchDelayMin)
        includeNote = s.optBoolean("includeNote", includeNote)
        markUncleared = s.optBoolean("markUncleared", markUncleared)
        keepDays = s.optInt("keepDays", keepDays)
        reviewMode = s.optBoolean("reviewMode", reviewMode)
        alertsOn = s.optBoolean("alertsOn", alertsOn)
        capturedOn = s.optBoolean("capturedOn", capturedOn)
        askNoCategory = s.optBoolean("askNoCategory", askNoCategory)
        dailySummary = s.optBoolean("dailySummary", dailySummary)
        appLock = s.optBoolean("appLock", appLock)
        hideDetails = s.optBoolean("hideDetails", hideDetails)
        wallpaperColors = s.optBoolean("wallpaperColors", wallpaperColors)
        cashInIgnored = s.optBoolean("cashInIgnored", cashInIgnored)
        dismissMoneyPlus = s.optBoolean("dismissMoneyPlus", dismissMoneyPlus)
        spayLaterIgnored = s.optBoolean("spayLaterIgnored", spayLaterIgnored)
        plannedPayments = s.optBoolean("plannedPayments", plannedPayments)
        guessCategories = s.optBoolean("guessCategories", guessCategories)
        guessLabelId = s.optString("guessLabelId", guessLabelId)
        guessLabelName = s.optString("guessLabelName", guessLabelName)
        guessLabelChosen = s.optBoolean("guessLabelChosen", guessLabelChosen)
    }

    private fun rulesToJson(list: List<Rule>) = JSONArray().also { arr ->
        list.forEach {
            arr.put(
                JSONObject().put("pkg", it.pkg).put("label", it.label).put("match", it.match)
                    .put("accountId", it.accountId).put("accountName", it.accountName)
                    .put("accountCurrency", it.accountCurrency).put("default", it.isDefault)
            )
        }
    }

    private fun rulesFromJson(arr: JSONArray): List<Rule> = (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        Rule(
            o.getString("pkg"), o.optString("label"), o.optString("match"),
            o.getString("accountId"), o.optString("accountName"), o.optString("accountCurrency"),
            o.optBoolean("default"),
        )
    }

    private fun categoryRulesToJson(list: List<CategoryRule>) = JSONArray().also { arr ->
        list.forEach {
            arr.put(
                JSONObject().put("contains", it.contains).put("categoryId", it.categoryId)
                    .put("categoryName", it.categoryName)
            )
        }
    }

    private fun categoryRulesFromJson(arr: JSONArray): List<CategoryRule> = (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        CategoryRule(o.getString("contains"), o.getString("categoryId"), o.optString("categoryName"))
    }

    // --- Token encryption -------------------------------------------------------------------

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(stored: String?): String? {
        if (stored == null) return null
        return try {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val c = Cipher.getInstance(TRANSFORM)
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
            String(c.doFinal(raw, 12, raw.size - 12))
        } catch (e: Exception) {
            null
        }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private companion object {
        const val ALIAS = "wallet_token"
        const val MAX_GUESSED = 500
        const val TRANSFORM = "AES/GCM/NoPadding"

        // Settings and the listener service share one process, so a plain cache is enough.
        @Volatile
        var cached: Pair<List<Rule>, Map<String, List<Rule>>>? = null
    }
}
