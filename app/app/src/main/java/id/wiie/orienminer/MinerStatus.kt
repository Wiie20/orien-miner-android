package id.wiie.orienminer

import org.json.JSONObject

/**
 * One snapshot of the mining session, as the Rust bridge reports it
 * (core::Status::to_json in jni-bridge/src/lib.rs). Plain data; the
 * service polls it, the activity renders it.
 */
data class MinerStatus(
    /** stopped | connecting | warming | mining */
    val phase: String,
    val address: String,
    val epoch: Long,
    /** About one try in this many makes a share. */
    val oneIn: Long,
    val triesPerSecond: Double,
    /** Shares found this session. */
    val found: Long,
    /** Shares the validators took this session. */
    val taken: Long,
    /** The mined account's balance, formatted by the official
     *  `coins()` (up to nine decimals), or null before the first
     *  checkpoint is followed. */
    val balance: String?,
    /** RandomX fell back to light mode (no 2 GB dataset). */
    val light: Boolean,
    val largePages: Boolean,
    val threads: Int,
    val validators: Int,
    val startedUnix: Long,
    val error: String?,
    /** The desktop miner's log lines, oldest first. */
    val log: List<String>,
) {
    val running: Boolean get() = phase != "stopped"

    /** "6fb0c1d4…f42b" — the form the desktop tools print. */
    fun shortAddress(): String =
        if (address.length > 12) address.substring(0, 8) + "…" + address.substring(address.length - 4)
        else address

    companion object {
        fun stopped(): MinerStatus = MinerStatus(
            phase = "stopped", address = "", epoch = 0, oneIn = 0,
            triesPerSecond = 0.0, found = 0, taken = 0, balance = null,
            light = false, largePages = false, threads = 0, validators = 0,
            startedUnix = 0, error = null, log = emptyList(),
        )

        fun parse(json: String): MinerStatus {
            val o = JSONObject(json)
            val logArray = o.optJSONArray("log")
            val log = buildList {
                if (logArray != null) for (i in 0 until logArray.length()) add(logArray.optString(i))
            }
            return MinerStatus(
                phase = o.optString("phase", "stopped"),
                address = o.optString("address", ""),
                epoch = o.optLong("epoch", 0),
                oneIn = o.optLong("oneIn", 0),
                triesPerSecond = o.optDouble("triesPerSecond", 0.0),
                found = o.optLong("found", 0),
                taken = o.optLong("taken", 0),
                balance = if (o.isNull("balance")) null else o.optString("balance"),
                light = o.optBoolean("light", false),
                largePages = o.optBoolean("largePages", false),
                threads = o.optInt("threads", 0),
                validators = o.optInt("validators", 0),
                startedUnix = o.optLong("startedUnix", 0),
                error = if (o.isNull("error")) null else o.optString("error"),
                log = log,
            )
        }
    }
}

/**
 * The one live status, shared between MinerService (publisher) and
 * MainActivity (renderer) in this single-process app.
 */
object MinerHub {
    @Volatile
    var latest: MinerStatus = MinerStatus.stopped()
        private set

    private val listeners = mutableSetOf<(MinerStatus) -> Unit>()

    fun publish(status: MinerStatus) {
        latest = status
        val snapshot = synchronized(listeners) { listeners.toList() }
        for (listener in snapshot) listener(status)
    }

    fun addListener(listener: (MinerStatus) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
    }

    fun removeListener(listener: (MinerStatus) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }
}
