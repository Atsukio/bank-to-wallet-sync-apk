package app.banksync

import android.app.KeyguardManager
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.text.HtmlCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.color.DynamicColors
import com.google.android.material.snackbar.Snackbar

/** Wallet connection, category rules and every option. Changes save as they're made, each with a "Saved"; there's no Save button. */
class SettingsActivity : LockedActivity() {
    private lateinit var settings: Settings
    private lateinit var store: Store
    private var editingToken = false

    private val tokenInput get() = findViewById<EditText>(R.id.tokenInput)
    private val attemptsInput get() = findViewById<EditText>(R.id.attemptsInput)
    private val delayInput get() = findViewById<EditText>(R.id.delayInput)
    private val keepInput get() = findViewById<EditText>(R.id.keepInput)
    private val catchUpInput get() = findViewById<EditText>(R.id.catchUpInput)
    private val ignoreInput get() = findViewById<EditText>(R.id.ignoreInput)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        settings = Settings(this)
        store = Store.get(this)
        applyInsets(findViewById(R.id.root), findViewById(R.id.scroll))
        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

        attemptsInput.setText(settings.maxAttempts.toString())
        delayInput.setText(settings.batchDelayMin.toString())
        keepInput.setText(settings.keepDays.toString())
        catchUpInput.setText(settings.catchUpHours.toString())
        ignoreInput.setText(settings.ignoreWords)
        // A typed value saves once the user is done with it: Done or Next on the keyboard, or another field.
        for (input in listOf(ignoreInput, catchUpInput, delayInput, attemptsInput, keepInput)) {
            input.setOnFocusChangeListener { _, focused -> if (!focused) saveTyped()?.let(::toast) }
            input.setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE || action == EditorInfo.IME_ACTION_NEXT) saveTyped()?.let(::toast)
                false
            }
        }

        switch(R.id.pausedSwitch, settings.paused) { settings.paused = it }
        switch(R.id.reviewSwitch, settings.reviewMode) {
            settings.reviewMode = it
            if (it) askForNotificationPermission()
        }
        switch(R.id.retrySwitch, settings.autoRetry) { settings.autoRetry = it }
        switch(R.id.noticesSwitch, settings.skipNotices) { settings.skipNotices = it }
        switch(R.id.wifiSwitch, settings.wifiOnly) {
            settings.wifiOnly = it
            // A job already waiting keeps its old network rule unless it's replaced.
            if (store.counts()[Store.PENDING] > 0) Uploader.schedule(this, replace = true)
        }
        switch(R.id.noteSwitch, settings.includeNote) { settings.includeNote = it }
        switch(R.id.unclearedSwitch, settings.markUncleared) { settings.markUncleared = it }
        switch(R.id.alertsSwitch, settings.alertsOn) {
            settings.alertsOn = it
            if (it) askForNotificationPermission()
        }
        switch(R.id.capturedSwitch, settings.capturedOn) {
            settings.capturedOn = it
            if (it) askForNotificationPermission()
        }
        switch(R.id.summarySwitch, settings.dailySummary) {
            settings.dailySummary = it
            Summary.schedule(this)
            if (it) askForNotificationPermission()
        }
        switch(R.id.askNoCategorySwitch, settings.askNoCategory) {
            settings.askNoCategory = it
            if (it) askForNotificationPermission()
        }
        switch(R.id.cashInSwitch, settings.cashInIgnored) { settings.cashInIgnored = it }
        switch(R.id.plannedSwitch, settings.plannedPayments) { settings.plannedPayments = it }
        if (DynamicColors.isDynamicColorAvailable()) {
            // Colours are set as a screen opens, so this one is redrawn now and the home screen on return.
            switch(R.id.wallpaperSwitch, settings.wallpaperColors) {
                settings.wallpaperColors = it
                window.decorView.postDelayed({ if (!isFinishing) recreate() }, 250)
            }
        } else {
            findViewById<View>(R.id.wallpaperSwitch).visibility = View.GONE
            findViewById<View>(R.id.wallpaperHint).visibility = View.GONE
        }
        findViewById<MaterialSwitch>(R.id.lockSwitch).apply {
            isChecked = settings.appLock
            setOnCheckedChangeListener { button, on ->
                if (on && !getSystemService(KeyguardManager::class.java).isDeviceSecure) {
                    button.isChecked = false
                    toast("Set a screen lock on your phone first")
                } else if (settings.appLock != on) {
                    // Turning it back off above lands here too; that's no change, so no "Saved" over the warning.
                    settings.appLock = on
                    toast(SAVED)
                }
            }
        }

        findViewById<TextView>(R.id.tokenHelp).apply {
            text = HtmlCompat.fromHtml(
                "Get one in the <a href=\"$WEB_APP\">Wallet web app</a> under Settings (REST API). " +
                    "<a href=\"$API_INFO\">More about the REST API</a>",
                HtmlCompat.FROM_HTML_MODE_COMPACT
            )
            movementMethod = LinkMovementMethod.getInstance()
        }
        findViewById<Button>(R.id.tokenCheck).setOnClickListener { checkToken() }
        val changeToken = View.OnClickListener {
            editingToken = !editingToken
            tokenInput.text = null
            renderToken()
            if (editingToken) tokenInput.requestFocus()
        }
        findViewById<Button>(R.id.tokenChange).setOnClickListener(changeToken)
        findViewById<Button>(R.id.tokenChangeShort).setOnClickListener(changeToken)
        findViewById<Button>(R.id.addAppButton).setOnClickListener {
            Pickers.addRule(this, settings.token, it as Button, onAdded = { renderRules() }, onError = ::toast)
        }
        findViewById<Button>(R.id.addCategoryButton).setOnClickListener {
            Pickers.addCategoryRule(this, settings.token, it as Button, onAdded = ::renderCategories, onError = ::toast)
        }

        link(R.id.walletDataRow, R.drawable.ic_sync, "Learned from Wallet") { refreshWalletData() }
        link(R.id.memoryRow, R.drawable.ic_label, "Remembered choices") { forgetChoices() }
        link(R.id.guessRow, R.drawable.ic_help, "Guess new merchants") { chooseGuessing() }
        link(R.id.plannedRow, R.drawable.ic_schedule, "Planned payments") { checkPlanned() }
        link(R.id.accessRow, R.drawable.ic_notifications, "Notification access") { Permissions.askAccess(this) }
        link(R.id.batteryRow, R.drawable.ic_battery, "Battery use") { Permissions.openBatterySettings(this) }
        link(R.id.changelogRow, R.drawable.ic_new_releases, "What's new") {
            Dialogs.showChangelog(this, "Changelog", Changelog.releases)
        }
        linkText(R.id.changelogRow).text = "Version ${Changelog.installed(this).second} · tap for every change"
    }

    override fun onResume() {
        super.onResume()
        renderToken()
        renderRules()
        renderCategories()
        renderPlanned()
        findViewById<View>(R.id.accessRow).findViewById<TextView>(R.id.linkText).text =
            if (Permissions.accessEnabled(this)) "Allowed" else "Off: bank alerts can't be read"
        findViewById<View>(R.id.batteryRow).findViewById<TextView>(R.id.linkText).text =
            if (Permissions.batteryExempt(this)) "Unrestricted" else "Optimised: some phones may stop the app"
    }

    /** Anything still being typed is saved on leaving the screen; the snackbar would go with it, so a toast says so. */
    override fun onPause() {
        super.onPause()
        saveTyped()?.let { Toast.makeText(this, if (it == SAVED) "Settings saved" else it, Toast.LENGTH_SHORT).show() }
    }

    /**
     * Saves the typed values, so a half-typed number never takes effect before the user is done with it.
     * Returns what to tell the user, or null when nothing changed. A field left empty or not a number
     * goes back to the saved value, and one outside the allowed range shows the value that was kept.
     */
    private fun saveTyped(): String? {
        var changed = false
        var corrected = false
        fun number(input: EditText, get: () -> Int, set: (Int) -> Unit) {
            val typed = input.text.toString().trim().toIntOrNull()
            if (typed != null && typed != get()) {
                set(typed)
                changed = true
            }
            if (input.text.toString() != get().toString()) {
                input.setText(get().toString())
                corrected = true
            }
        }
        if (ignoreInput.text.toString() != settings.ignoreWords) {
            settings.ignoreWords = ignoreInput.text.toString()
            changed = true
        }
        number(catchUpInput, { settings.catchUpHours }) { settings.catchUpHours = it }
        number(delayInput, { settings.batchDelayMin }) { settings.batchDelayMin = it }
        number(attemptsInput, { settings.maxAttempts }) { settings.maxAttempts = it }
        number(keepInput, { settings.keepDays }) { settings.keepDays = it }
        return when {
            corrected -> if (changed) "Saved, within the allowed range" else "Not saved: kept the earlier value"
            changed -> SAVED
            else -> null
        }
    }

    /** A switch that saves as it's flipped and says so. */
    private fun switch(id: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        findViewById<MaterialSwitch>(id).apply {
            isChecked = value
            setOnCheckedChangeListener { _, on ->
                onChange(on)
                toast(SAVED)
            }
        }
    }

    private fun link(id: Int, icon: Int, title: String, onClick: () -> Unit) {
        findViewById<View>(id).apply {
            findViewById<ImageView>(R.id.linkIcon).setImageResource(icon)
            findViewById<TextView>(R.id.linkTitle).text = title
            setOnClickListener { onClick() }
        }
    }

    private fun renderRules() =
        Pickers.renderRules(this, findViewById<LinearLayout>(R.id.rulesList), settings, onMessage = ::toast, onUndo = ::undoable)

    private fun renderCategories() {
        Pickers.renderCategoryRules(this, findViewById<LinearLayout>(R.id.categoriesList), settings, onUndo = ::undoable)
        val d = WalletCache.get(this)
        linkText(R.id.walletDataRow).text = if (d.rulesAt == 0L) {
            "Nothing yet. Tap to load your Wallet rules and past records."
        } else {
            val ago = android.text.format.DateUtils.getRelativeTimeSpanString(maxOf(d.rulesAt, d.historyAt))
            "${d.rules.size} Wallet rule(s), ${d.history.size} past record(s) · updated $ago. Tap to refresh."
        }
        val n = settings.categoryMemory().size
        linkText(R.id.memoryRow).text =
            if (n == 0) "None yet. Change a transaction's category to teach it." else "$n merchant(s). Tap to forget them."
        val state = when {
            !settings.guessCategories -> "Off: a merchant nothing else knows gets no category"
            settings.guessLabelId.isEmpty() -> "On, without a label. Tap to label guesses in Wallet."
            else -> "On, labelled \"${settings.guessLabelName}\" in Wallet"
        }
        // Which of Wallet's standard categories the built-in list can use on this account.
        val found = if (!settings.guessCategories || d.categories.isEmpty()) "" else {
            val missing = CategoryGuess.missing(d.categories)
            val all = StdCategory.entries.size
            "\nFinds ${all - missing.size} of $all standard categories" +
                if (missing.isEmpty()) "" else ". Not found: " + missing.take(4).joinToString("; ") +
                    if (missing.size > 4) " and ${missing.size - 4} more" else ""
        }
        // What Wallet last said against the label, word for word, so it can be acted on.
        val problem = settings.guessLabelProblem.takeIf { it.isNotEmpty() && settings.guessCategories }?.let { "\nWallet: $it" }.orEmpty()
        linkText(R.id.guessRow).text = state + found + problem
    }

    /**
     * Guessing off, on without a label, or on with one of the user's Wallet labels (or a new one), in one
     * list. The labels are fetched each time, as they're only needed here.
     */
    private fun chooseGuessing() {
        val token = settings.token
        if (token.isEmpty()) return toast("Connect to Wallet first")
        linkText(R.id.guessRow).text = "Loading your Wallet labels…"
        Thread {
            val labels = runCatching { WalletApi.labels(token) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                renderCategories()
                val list = labels.getOrElse { return@runOnUiThread toast("Couldn't load your Wallet labels: ${it.message}") }
                val items = listOf("Off", "On, without a label") + list.map { "On, labelled \"${it.name}\"" } + "On, with a new label…"
                val current = when {
                    !settings.guessCategories -> 0
                    settings.guessLabelId.isEmpty() -> 1
                    else -> list.indexOfFirst { it.id == settings.guessLabelId }.let { if (it < 0) -1 else it + 2 }
                }
                com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Guess new merchants")
                    .setSingleChoiceItems(items.toTypedArray(), current) { d, i ->
                        d.dismiss()
                        when (i) {
                            0 -> setGuessing(false, null)
                            1 -> setGuessing(true, null)
                            items.size - 1 -> newGuessLabel()
                            else -> setGuessing(true, list[i - 2])
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }.start()
    }

    private fun setGuessing(on: Boolean, label: WalletApi.Label?) {
        settings.guessCategories = on
        settings.guessLabelChosen = true
        settings.guessLabelProblem = ""
        if (on) {
            settings.guessLabelId = label?.id.orEmpty()
            settings.guessLabelName = label?.name.orEmpty()
        }
        renderCategories()
        toast(SAVED)
    }

    /** Makes a label in Wallet for guesses, named as the user likes, and uses it. */
    private fun newGuessLabel() {
        val token = settings.token
        val input = EditText(this).apply {
            setText("Unverified category")
            setSelection(text.length)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val box = android.widget.FrameLayout(this).apply {
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("New Wallet label")
            .setMessage("Guessed records get this label in Wallet. Filter by it there, and take it off once you've checked one.")
            .setView(box)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { return@setPositiveButton }
                Thread {
                    val made = runCatching { WalletApi.createLabel(token, name) }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        made.onSuccess { setGuessing(true, it) }.onFailure {
                            settings.guessLabelProblem = "Creating \"$name\" failed: ${it.message}"
                            renderCategories()
                            toast("Couldn't create the label: ${it.message}")
                        }
                    }
                }.start()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun linkText(row: Int) = findViewById<View>(row).findViewById<TextView>(R.id.linkText)

    private fun renderPlanned() {
        val d = WalletCache.get(this)
        linkText(R.id.plannedRow).text = if (d.plannedAt == 0L) {
            "Not loaded yet. Tap to check what Wallet has."
        } else {
            val ago = android.text.format.DateUtils.getRelativeTimeSpanString(d.plannedAt)
            "${d.planned.size} still to pay · updated $ago. Tap to check."
        }
    }

    /**
     * Loads planned payments now and shows what Wallet's answers look like (counts and field names only,
     * so it can be shared), to confirm how [Planned] reads them on a real account.
     */
    private fun checkPlanned() {
        val token = settings.token
        if (token.isEmpty()) return toast("Connect to Wallet first")
        linkText(R.id.plannedRow).text = "Asking Wallet…"
        Thread {
            val result = runCatching {
                val orders = WalletApi.standingOrders(token)
                val items = WalletApi.standingOrderItems(token, WalletCache.plannedSince())
                val closed = WalletCache.usePlanned(this, token, orders, items)
                // Still held after that: has Wallet moved on from them (paid or skipped) without a record turning up?
                val read = orders.mapNotNull { Planned.order(it) }
                val held = Store.get(this).planned()
                fun count(test: (String, Long) -> Boolean) = held.count { r -> r.planId?.let { id -> r.planDue?.let { test(id, it) } } == true }
                val counted = count { id, due -> Planned.countedPaid(read, id, due) }
                val moved = count { id, due -> Planned.movedOn(read, id, due) }
                Planned.check(orders, items, System.currentTimeMillis()) +
                    "\n\nStill held here: ${held.size}, of which Wallet counts as paid: $counted, due date moved on: $moved" +
                    (if (counted + moved > 0) " (no record of that amount found in the account yet)" else "") +
                    Planned.heldCheck(orders, held.mapNotNull { r -> r.planId?.let { id -> r.planDue?.let { id to it } } }, System.currentTimeMillis())
                        .let { if (it.isEmpty()) "" else "\n$it" } +
                    if (closed > 0) "\n\nMarked done: $closed held transaction(s) Wallet now has as paid." else ""
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                renderPlanned()
                result.onSuccess { text ->
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setTitle("Planned payments")
                        .setMessage("$text\n\nNo names or amounts are shown, so this is safe to share.")
                        .setPositiveButton("OK", null)
                        .setNeutralButton("Copy") { _, _ ->
                            getSystemService(android.content.ClipboardManager::class.java)
                                .setPrimaryClip(android.content.ClipData.newPlainText("Planned payments check", text))
                        }
                        .show()
                }.onFailure { toast("Couldn't load planned payments: ${it.message}") }
            }
        }.start()
    }

    private fun refreshWalletData() {
        val token = settings.token
        if (token.isEmpty()) return toast("Connect to Wallet first")
        linkText(R.id.walletDataRow).text = "Loading from Wallet…"
        Thread {
            val ok = WalletCache.refresh(this, token, force = true)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                renderCategories()
                if (!ok) toast("Couldn't load everything from Wallet. Try again later.")
            }
        }.start()
    }

    private fun forgetChoices() {
        if (settings.categoryMemory().isEmpty()) return
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Forget remembered choices?")
            .setMessage("New transactions from those merchants will be categorised by your rules and past records instead.")
            .setPositiveButton("Forget") { _, _ ->
                settings.forgetCategories()
                renderCategories()
            }
            .setNegativeButton("Cancel", null)
            .show()
            .danger(android.content.DialogInterface.BUTTON_POSITIVE)
    }

    /**
     * The connection card always says where things stand. With a token saved, the field stays hidden
     * behind "Change token"; with none, it's shown straight away. A working token shrinks the card
     * to one line, like the home screen's status card when all is well.
     */
    private fun renderToken() {
        val hasToken = settings.token.isNotEmpty()
        val editing = editingToken || !hasToken
        val problem = !hasToken || settings.authError
        val compact = !editing && !problem && settings.tokenVerified
        findViewById<TextView>(R.id.tokenStatus).apply {
            when {
                !hasToken -> status("Not connected. Paste your Wallet API token to start sending transactions.", Status.BAD)
                settings.authError -> status("Wallet rejected the saved token. Transactions are waiting until you change it.", Status.BAD)
                settings.tokenVerified -> status("Connected", Status.GOOD)
                else -> status("Token saved but not checked yet.", Status.WARN)
            }
        }
        findViewById<View>(R.id.tokenActions).visibility = if (compact) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tokenChangeShort).visibility = if (compact) View.VISIBLE else View.GONE
        findViewById<ImageView>(R.id.tokenIcon).let {
            when {
                problem -> it.badge(R.drawable.ic_error, Tone.BAD)
                settings.tokenVerified -> it.badge(R.drawable.ic_check_circle, Tone.GOOD)
                else -> it.badge(R.drawable.ic_wallet, Tone.NEUTRAL)
            }
        }
        findViewById<View>(R.id.tokenEdit).visibility = if (editing) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.tokenCheck).text = if (editing) "Save and check" else "Check connection"
        findViewById<Button>(R.id.tokenChange).apply {
            visibility = if (hasToken) View.VISIBLE else View.GONE
            text = if (editing) "Cancel" else "Change token"
        }
    }

    /**
     * Checks the token being typed, or the saved one. A new token is saved only once Wallet accepts
     * it, so a typo can't break a working connection.
     */
    private fun checkToken() {
        val editing = editingToken || settings.token.isEmpty()
        val token = if (editing) tokenInput.text.toString().trim() else settings.token
        if (token.isEmpty()) return toast("Paste your token first")
        val button = findViewById<Button>(R.id.tokenCheck).apply { isEnabled = false }
        val status = findViewById<TextView>(R.id.tokenStatus)
        status.status("Checking…", Status.WARN)
        Pickers.withAccounts(this, token, onError = {
            button.isEnabled = true
            renderToken()
            status.status(if (editing && settings.token.isNotEmpty()) "$it. Your saved token hasn't changed." else it, Status.BAD)
        }) { accounts ->
            button.isEnabled = true
            if (editing) settings.token = token
            settings.tokenVerified = true
            settings.authError = false
            editingToken = false
            tokenInput.text = null
            if (store.counts()[Store.PENDING] > 0) Uploader.schedule(this, 0, replace = true)
            renderToken()
            status.status("Connected · ${accounts.size} account${if (accounts.size == 1) "" else "s"}", Status.GOOD)
            refreshWalletData()
        }
    }

    private fun toast(msg: String) = Snackbar.make(findViewById(R.id.root), msg, Snackbar.LENGTH_SHORT).show()

    private fun undoable(msg: String, undo: () -> Unit) =
        Snackbar.make(findViewById(R.id.root), msg, Snackbar.LENGTH_LONG).setAction("Undo") { undo() }.show()

    private companion object {
        const val SAVED = "Saved"
    }
}
