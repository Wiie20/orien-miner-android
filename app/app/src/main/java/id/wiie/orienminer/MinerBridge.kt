package id.wiie.orienminer

/**
 * JNI surface to the Rust `orien-miner-bridge` crate
 * (liborien_miner_bridge.so), which wraps the official `orien-net`
 * library WITH its mining half enabled (RandomX on) — the same code
 * the desktop `orien mine` runs.
 *
 * This app is a standalone companion to the Orien Wallet, not a part
 * of it: the wallet contains no mining code, and this miner contains
 * no wallet code. Mining needs no secret — every function here takes
 * a PUBLIC address at most. There is no seed phrase, no private key
 * and no PIN anywhere in this app, by design.
 *
 * Status and start results travel as JSON strings; see MinerStatus.
 */
object MinerBridge {
    init {
        System.loadLibrary("orien_miner_bridge")
    }

    /** Whether the text is a well-formed 64-character Orien address. */
    external fun nativeValidateAddress(address: String): Boolean

    /**
     * Starts mining for the given public address on [threads] threads.
     * [filesDir] is the app's private files dir; the bridge keeps one
     * public file there (the followed chain head — checkpoint-verified
     * public data, no secrets). Returns {"ok":true} or
     * {"ok":false,"error":"…"}.
     */
    external fun nativeStartMiner(address: String, threads: Int, filesDir: String): String

    /** Stops the live session, if any. Returns whether one was running. */
    external fun nativeStopMiner(): Boolean

    /** Changes the live session's thread count (takes effect within a
     *  few seconds; the prepared RandomX dataset is kept). */
    external fun nativeSetThreads(threads: Int)

    /** The session snapshot as JSON (see MinerStatus.parse). */
    external fun nativeMinerStatus(): String
}
