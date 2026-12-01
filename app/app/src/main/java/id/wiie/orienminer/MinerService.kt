package id.wiie.orienminer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import org.json.JSONObject

/**
 * Owns the mining session so it keeps running with the screen off:
 * a foreground service with a live status notification (hashrate +
 * session shares), holding a partial wake lock only while a session
 * runs. All native calls happen on this service's handler thread —
 * nativeStopMiner blocks until the mining threads wind down.
 *
 * The dashboard (MainActivity) sends intents; the service publishes
 * every poll to MinerHub for the dashboard to render.
 */
class MinerService : Service() {

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var sessionActive = false
    @Volatile private var polling = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("miner-service")
        thread.start()
        handler = Handler(thread.looper)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Mining status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Hashrate and shares of the running mining session"
                setShowBadge(false)
            }
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
                val threads = intent.getIntExtra(EXTRA_THREADS, 2)
                if (!sessionActive) startSession(address, threads)
            }
            ACTION_SET_THREADS -> {
                val threads = intent.getIntExtra(EXTRA_THREADS, 2)
                handler.post { MinerBridge.nativeSetThreads(threads) }
            }
            ACTION_STOP -> stopSession()
        }
        return START_STICKY
    }

    private fun startSession(address: String, threads: Int) {
        sessionActive = true
        startForeground(NOTIFICATION_ID, notification(MinerHub.latest))
        acquireWakeLock()
        handler.post {
            val reply = MinerBridge.nativeStartMiner(address, threads, filesDir.absolutePath)
            val ok = runCatching { JSONObject(reply).optBoolean("ok", false) }.getOrDefault(false)
            if (!ok) {
                val error = runCatching { JSONObject(reply).optString("error") }.getOrNull()
                MinerHub.publish(MinerStatus.stopped().copy(error = error ?: "could not start"))
                mainHandler.post { endService() }
                return@post
            }
            polling = true
            handler.post(poll)
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (!polling) return
            val status = runCatching { MinerStatus.parse(MinerBridge.nativeMinerStatus()) }
                .getOrDefault(MinerHub.latest)
            MinerHub.publish(status)
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, notification(status))
            if (status.phase == "stopped" && sessionActive) {
                // The loop ended on its own (it only ends on stop, so
                // this is a belt-and-braces path): wind the service down.
                mainHandler.post { endService() }
                return
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    private fun stopSession() {
        if (!sessionActive) {
            stopSelf()
            return
        }
        polling = false
        handler.post {
            MinerBridge.nativeStopMiner()
            MinerHub.publish(MinerStatus.stopped())
            mainHandler.post { endService() }
        }
    }

    /** Releases everything and stops; always called on the main thread. */
    private fun endService() {
        sessionActive = false
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        polling = false
        if (sessionActive) {
            // Best effort: ask the loop to stop without blocking the
            // main thread on the join.
            handler.post { MinerBridge.nativeStopMiner() }
        }
        releaseWakeLock()
        thread.quitSafely()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val power = getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OrienMiner::mining").apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.takeIf { !it.isHeld }?.acquire(MAX_WAKE_MS)
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    private fun notification(status: MinerStatus): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = when (status.phase) {
            "mining" -> "${formatRate(status.triesPerSecond)} tries/s · " +
                "${status.found} found · ${status.taken} taken"
            "warming" -> "Getting RandomX ready…"
            "connecting" -> "Connecting to the validators…"
            else -> "Starting…"
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_miner)
            .setContentTitle("Orien Miner — ${status.phase.replaceFirstChar { it.uppercase() }}")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        const val ACTION_START = "id.wiie.orienminer.START"
        const val ACTION_STOP = "id.wiie.orienminer.STOP"
        const val ACTION_SET_THREADS = "id.wiie.orienminer.SET_THREADS"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_THREADS = "threads"

        private const val CHANNEL_ID = "mining"
        private const val NOTIFICATION_ID = 1
        private const val POLL_MS = 2_000L

        /** The wake lock's safety cap: 12 hours, then it lets go even
         *  if the session somehow outlives every stop path. */
        private const val MAX_WAKE_MS = 12 * 60 * 60 * 1000L

        fun startIntent(context: Context, address: String, threads: Int): Intent =
            Intent(context, MinerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ADDRESS, address)
                putExtra(EXTRA_THREADS, threads)
            }

        fun stopIntent(context: Context): Intent =
            Intent(context, MinerService::class.java).apply { action = ACTION_STOP }

        fun threadsIntent(context: Context, threads: Int): Intent =
            Intent(context, MinerService::class.java).apply {
                action = ACTION_SET_THREADS
                putExtra(EXTRA_THREADS, threads)
            }

        /** "312" / "12.450" / "1.5 M" — the desktop's rate, grouped
         *  the Indonesian way (dots), as on the wallet's screens. */
        fun formatRate(triesPerSecond: Double): String = when {
            triesPerSecond >= 1e6 -> String.format("%.1f M", triesPerSecond / 1e6)
            else -> String.format("%,d", triesPerSecond.toLong()).replace(',', '.')
        }
    }
}
