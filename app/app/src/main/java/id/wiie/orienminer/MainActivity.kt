package id.wiie.orienminer

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import org.json.JSONObject

/**
 * The miner dashboard, mirroring the desktop miner as the owner asked:
 * the desktop's own facts, in the desktop wallet's dark pearl-violet
 * world — status, a BIG hashrate in tries/second, shares found/taken
 * this session, the epoch, the mined account's balance, the active
 * address, a big Start/Stop, a 1–8 thread picker (default 2), session
 * uptime, and the desktop log lines at the bottom.
 *
 * The address field starts EMPTY (the owner's correction, the same
 * rule as the wallet's swap form: "biarin paste sendiri") — the user
 * pastes the address themselves with the Paste button. The app holds
 * no secret of any kind: no seed phrase, no private key, no PIN.
 */
class MainActivity : Activity() {

    // The wallet's UNGU palette (desktop pearl-violet), value for value.
    private val bgTop = 0xFF191924.toInt()
    private val bgMid = 0xFF12121C.toInt()
    private val bgBottom = 0xFF0C0C13.toInt()
    private val accent = 0xFFB8C7FF.toInt()
    private val accentInk = 0xFF2B2C31.toInt()
    private val primary = 0xFFEDF3F7.toInt()
    private val secondary = 0xFF9DB2C3.toInt()
    private val muted = 0xFF6E8296.toInt()
    private val card = 0xFF1A2433.toInt()
    private val cardStroke = 0xFF263242.toInt()
    private val inset = 0xFF121A26.toInt()
    private val danger = 0xFFC4554D.toInt()
    private val dangerText = 0xFFFF7A72.toInt()
    private val amber = 0xFFE0A83E.toInt()
    private val teal = 0xFF57BFA6.toInt()

    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private lateinit var rateText: TextView
    private lateinit var modeText: TextView
    private lateinit var foundText: TextView
    private lateinit var takenText: TextView
    private lateinit var epochText: TextView
    private lateinit var balanceText: TextView
    private lateinit var networkText: TextView
    private lateinit var uptimeText: TextView
    private lateinit var addressInput: EditText
    private lateinit var addressError: TextView
    private lateinit var activeAddressText: TextView
    private lateinit var startButton: TextView
    private lateinit var logText: TextView
    private lateinit var keepScreenSwitch: Switch
    private val threadChips = mutableListOf<TextView>()

    private var chosenThreads = 2
    private var lastStatus: MinerStatus = MinerStatus.stopped()

    private val listener: (MinerStatus) -> Unit = { status ->
        runOnUiThread { render(status) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        chosenThreads = prefs.getInt(PREF_THREADS, 2).coerceIn(1, 8)
        buildUi()
        keepScreenSwitch.isChecked = prefs.getBoolean(PREF_KEEP_SCREEN, false)
        applyKeepScreen(keepScreenSwitch.isChecked)
        render(MinerHub.latest)
    }

    override fun onStart() {
        super.onStart()
        MinerHub.addListener(listener)
        render(MinerHub.latest)
    }

    override fun onStop() {
        MinerHub.removeListener(listener)
        super.onStop()
    }

    // -- UI construction ------------------------------------------------

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(bgTop, bgMid, bgBottom),
            )
        }
        val scroll = ScrollView(this).apply {
            addView(root)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(bgTop, bgMid, bgBottom),
            )
        }
        setContentView(scroll)

        // Header: name + status.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "ORIEN MINER"
            setTextColor(primary)
            textSize = 20f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        statusDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(muted)
            }
        }
        header.addView(statusDot, LinearLayout.LayoutParams(dp(10), dp(10)).apply {
            rightMargin = dp(8)
        })
        statusText = TextView(this).apply {
            text = "Stopped"
            setTextColor(secondary)
            textSize = 14f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        header.addView(statusText)
        root.addView(header)

        // The tagline, as on the desktop wallet's Home.
        root.addView(TextView(this).apply {
            text = "Built for the Quantum Age"
            setTextColor(muted)
            textSize = 15f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })

        // The big hashrate.
        rateText = TextView(this).apply {
            text = "0"
            setTextColor(primary)
            textSize = 56f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(rateText)
        root.addView(TextView(this).apply {
            text = "TRIES / SECOND"
            setTextColor(muted)
            textSize = 12f
            letterSpacing = 0.22f
            gravity = Gravity.CENTER
        })
        modeText = TextView(this).apply {
            setTextColor(amber)
            textSize = 13f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
            visibility = View.GONE
        }
        root.addView(modeText)

        // Session stats card: found / taken / epoch / balance.
        val stats = cardLayout()
        val row1 = statRow()
        foundText = statCell(row1, "SHARES FOUND", "0")
        takenText = statCell(row1, "TAKEN BY VALIDATORS", "0")
        stats.addView(row1)
        val row2 = statRow()
        epochText = statCell(row2, "EPOCH", "—")
        balanceText = statCell(row2, "BALANCE", "—")
        stats.addView(row2)
        root.addView(stats, topMargin(dp(18)))

        networkText = TextView(this).apply {
            setTextColor(muted)
            textSize = 13f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(networkText)

        // The big Start / Stop.
        startButton = TextView(this).apply {
            text = "Start mining"
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
            setOnClickListener { onStartStop() }
        }
        root.addView(startButton, topMargin(dp(16)))
        styleStartButton(running = false)

        uptimeText = TextView(this).apply {
            setTextColor(muted)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(uptimeText)
        activeAddressText = TextView(this).apply {
            setTextColor(secondary)
            textSize = 13f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
            visibility = View.GONE
        }
        root.addView(activeAddressText)

        // Address card: the field starts EMPTY; Paste is the way in.
        val addressCard = cardLayout()
        addressCard.addView(TextView(this).apply {
            text = "MINING ADDRESS"
            setTextColor(muted)
            textSize = 12f
            letterSpacing = 0.18f
        })
        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        addressInput = EditText(this).apply {
            hint = "Paste your Orien address"
            setHintTextColor(muted)
            setTextColor(primary)
            textSize = 14f
            typeface = Typeface.MONOSPACE
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            background = rounded(inset, cardStroke, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        addressRow.addView(addressInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val paste = TextView(this).apply {
            text = "Paste"
            setTextColor(accentInk)
            setBackgroundColor(accent)
            background = rounded(accent, accent, 12)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(11), dp(16), dp(11))
            setOnClickListener { pasteAddress() }
        }
        addressRow.addView(paste, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dp(8) })
        addressCard.addView(addressRow)
        addressError = TextView(this).apply {
            setTextColor(dangerText)
            textSize = 13f
            setPadding(0, dp(6), 0, 0)
            visibility = View.GONE
        }
        addressCard.addView(addressError)
        addressCard.addView(TextView(this).apply {
            text = "Mining pays this address. No password, no seed phrase — an address is public."
            setTextColor(muted)
            textSize = 12.5f
            setPadding(0, dp(8), 0, 0)
        })
        root.addView(addressCard, topMargin(dp(18)))

        // Threads card: 1–8 picker, default 2.
        val threadsCard = cardLayout()
        val threadsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        threadsHeader.addView(TextView(this).apply {
            text = "THREADS"
            setTextColor(muted)
            textSize = 12f
            letterSpacing = 0.18f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        threadsHeader.addView(TextView(this).apply {
            text = "more threads, more heat"
            setTextColor(muted)
            textSize = 12f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        })
        threadsCard.addView(threadsHeader)
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        for (n in 1..8) {
            val chip = TextView(this).apply {
                text = n.toString()
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, dp(9), 0, dp(9))
                setOnClickListener { chooseThreads(n) }
            }
            threadChips.add(chip)
            chips.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (n > 1) leftMargin = dp(6)
            })
        }
        threadsCard.addView(chips)
        // Keep-screen-on row.
        val keepRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, 0)
        }
        keepRow.addView(TextView(this).apply {
            text = "Keep screen on while the app is open"
            setTextColor(secondary)
            textSize = 14f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        keepScreenSwitch = Switch(this).apply {
            setOnCheckedChangeListener { _, checked ->
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(PREF_KEEP_SCREEN, checked).apply()
                applyKeepScreen(checked)
            }
        }
        keepRow.addView(keepScreenSwitch)
        threadsCard.addView(keepRow)
        root.addView(threadsCard, topMargin(dp(14)))
        styleThreadChips()

        // The desktop log, last lines.
        val logCard = cardLayout()
        logCard.addView(TextView(this).apply {
            text = "SESSION LOG"
            setTextColor(muted)
            textSize = 12f
            letterSpacing = 0.18f
        })
        logText = TextView(this).apply {
            text = "Not mining yet."
            setTextColor(secondary)
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(8), 0, 0)
            setLineSpacing(0f, 1.25f)
        }
        logCard.addView(logText)
        root.addView(logCard, topMargin(dp(14)))

        root.addView(TextView(this).apply {
            text = "Orien Miner v1.0.0 · UNOFFICIAL — a community app, not a Gnosys Labs app.\n" +
                "Mining runs in a foreground service and continues with the screen off."
            setTextColor(muted)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
            setLineSpacing(0f, 1.3f)
        })
    }

    private fun cardLayout(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(card, cardStroke, 18)
        setPadding(dp(16), dp(14), dp(16), dp(14))
    }

    private fun statRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun statCell(row: LinearLayout, label: String, value: String): TextView {
        val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cell.addView(TextView(this).apply {
            text = label
            setTextColor(muted)
            textSize = 11f
            letterSpacing = 0.14f
        })
        val valueView = TextView(this).apply {
            text = value
            setTextColor(primary)
            textSize = 19f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setPadding(0, dp(2), 0, 0)
        }
        cell.addView(valueView)
        row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return valueView
    }

    private fun rounded(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }

    private fun topMargin(margin: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = margin }

    private fun styleStartButton(running: Boolean) {
        if (running) {
            startButton.text = "Stop mining"
            startButton.setTextColor(dangerText)
            startButton.background = rounded(inset, danger, 16)
        } else {
            startButton.text = "Start mining"
            startButton.setTextColor(accentInk)
            startButton.background = rounded(accent, accent, 16)
        }
    }

    private fun styleThreadChips() {
        for ((index, chip) in threadChips.withIndex()) {
            if (index + 1 == chosenThreads) {
                chip.setTextColor(accentInk)
                chip.background = rounded(accent, accent, 10)
            } else {
                chip.setTextColor(secondary)
                chip.background = rounded(inset, cardStroke, 10)
            }
        }
    }

    // -- Actions ----------------------------------------------------------

    private fun pasteAddress() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip: ClipData? = clipboard.primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString() else null
        if (!text.isNullOrBlank()) {
            addressInput.setText(text.trim())
            addressInput.setSelection(addressInput.text.length)
            addressError.visibility = View.GONE
        }
    }

    private fun chooseThreads(n: Int) {
        chosenThreads = n
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(PREF_THREADS, n).apply()
        styleThreadChips()
        if (lastStatus.running) {
            startService(MinerService.threadsIntent(this, n))
        }
    }

    private fun applyKeepScreen(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun onStartStop() {
        if (lastStatus.running) {
            startService(MinerService.stopIntent(this))
            return
        }
        val address = addressInput.text.toString().trim()
        if (!MinerBridge.nativeValidateAddress(address)) {
            addressError.text = "That is not a 64-character Orien address."
            addressError.visibility = View.VISIBLE
            return
        }
        addressError.visibility = View.GONE
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        startForegroundService(MinerService.startIntent(this, address, chosenThreads))
    }

    // -- Rendering ----------------------------------------------------------

    private fun render(status: MinerStatus) {
        lastStatus = status
        val (dotColor, label) = when (status.phase) {
            "mining" -> teal to "Mining"
            "warming" -> amber to "Getting RandomX ready…"
            "connecting" -> amber to "Connecting…"
            else -> muted to "Stopped"
        }
        (statusDot.background as? GradientDrawable)?.setColor(dotColor)
        statusText.text = label
        statusText.setTextColor(if (status.running) secondary else muted)

        rateText.text = MinerService.formatRate(status.triesPerSecond)
        modeText.visibility = if (status.running && status.light) View.VISIBLE else View.GONE
        if (status.light) modeText.text = "light mode — this phone mines several times slower"

        foundText.text = group(status.found)
        takenText.text = group(status.taken)
        epochText.text = if (status.epoch > 0) status.epoch.toString() else "—"
        balanceText.text = status.balance?.let { "$it ORN" } ?: "—"

        networkText.text = when {
            status.epoch > 0 && status.oneIn > 0 ->
                "about 1 in ${group(status.oneIn)} tries makes a share · ${status.validators} validators"
            status.running -> "following the checkpoints…"
            else -> ""
        }

        styleStartButton(status.running)
        addressInput.isEnabled = !status.running
        if (status.running && status.address.isNotEmpty()) {
            activeAddressText.text = "mining for ${status.shortAddress()}"
            activeAddressText.visibility = View.VISIBLE
        } else {
            activeAddressText.visibility = View.GONE
        }
        uptimeText.text = if (status.running && status.startedUnix > 0) {
            val seconds = (System.currentTimeMillis() / 1000 - status.startedUnix).coerceAtLeast(0)
            "session " + String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
        } else ""

        logText.text = when {
            status.error != null && !status.running -> status.error
            status.log.isEmpty() -> "Not mining yet."
            else -> status.log.takeLast(8).joinToString("\n")
        }
        if (status.error != null && !status.running) {
            addressError.text = status.error
            addressError.visibility = View.VISIBLE
        }
    }

    private fun group(value: Long): String =
        String.format("%,d", value).replace(',', '.')

    companion object {
        private const val PREFS = "miner"
        private const val PREF_THREADS = "threads"
        private const val PREF_KEEP_SCREEN = "keepScreenOn"
    }
}
