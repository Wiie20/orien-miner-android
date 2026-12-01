//! Orien Miner bridge: the mining half of the official Orien Rust library
//! (`orien-net` with its default features — RandomX ON), exposed to the
//! standalone Orien Miner Android app over JNI.
//!
//! This crate is deliberately separate from the Orien Wallet bridge: the
//! wallet contains no mining code, and this miner contains no wallet code.
//! Mining needs no secret at all — `orien mine <address>` on the desktop
//! takes a public address, and so does every entry point here. There is no
//! seed phrase, no private key and no PIN anywhere in this app.
//!
//! The mining loop itself is upstream's `orien_net::miner::run_adjustable`,
//! the same function the desktop CLI runs: hourly epochs, the seed and
//! target taken from checkpoints the client verifies itself, every share
//! found handed to every validator.

use std::path::PathBuf;

/// Mainnet genesis, embedded at compile time from the verified copy
/// (`genesis-mainnet.json` in the project root, the same file the wallet
/// pins). SHA-256 of the embedded bytes:
/// 6b49dd08d9e6a81600c80ed5d792c3ec2e9ba5eb7945d283f9ce9c9a63234b58
pub static GENESIS_MAINNET_JSON: &str = include_str!("../../genesis-mainnet.json");

/// The pinned genesis, parsed and validated exactly as the wallet bridge
/// and `orien_net::keys::load_genesis` do.
fn pinned_genesis() -> Result<orien_ledger::Genesis, String> {
    let genesis: orien_ledger::Genesis = serde_json::from_str(GENESIS_MAINNET_JSON)
        .map_err(|e| format!("embedded genesis does not parse: {e}"))?;
    genesis
        .validate()
        .map_err(|e| format!("embedded genesis is invalid: {e}"))?;
    Ok(genesis)
}

/// Install (once) a panic hook that swallows the payload, as the wallet
/// bridge does: panic messages must never reach logcat. Panics are still
/// contained by `catch_unwind` at every JNI export.
fn install_panic_hook() {
    static ONCE: std::sync::Once = std::sync::Once::new();
    ONCE.call_once(|| {
        std::panic::set_hook(Box::new(|_| {}));
    });
}

// ---------------------------------------------------------------------------
// Mining core: plain Rust, no JNI types. The host harness (src/main.rs)
// drives this exact code, so what is verified on the desktop is what the
// phone runs.
// ---------------------------------------------------------------------------

pub mod core {
    use super::pinned_genesis;
    use orien_ledger::{coins, AccountId};
    use orien_net::client::{Client, Head};
    use orien_net::miner::{self, Event};
    use serde_json::json;
    use std::path::PathBuf;
    use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
    use std::sync::{Arc, Mutex};
    use std::thread::JoinHandle;
    use std::time::{SystemTime, UNIX_EPOCH};

    /// Receives the desktop-style log lines as mining goes ("epoch 236:
    /// about one try in … makes a share", "  311 tries a second; …").
    pub type LogSink = Arc<dyn Fn(&str) + Send + Sync>;

    /// How many log lines the status keeps for the dashboard's log view.
    const LOG_KEEP: usize = 40;

    /// A snapshot of the mining session, rendered as JSON for the app.
    #[derive(Clone, Default)]
    pub struct Status {
        /// stopped | connecting | warming | mining
        pub phase: String,
        pub address: String,
        pub epoch: u64,
        /// About one try in this many makes a share (u64::MAX / target).
        pub one_in: u64,
        pub tries_per_second: f64,
        /// Shares found this session (cumulative, as the desktop's
        /// per-round lines are not — the dashboard shows session totals).
        pub found: u64,
        /// Shares the validators took this session.
        pub taken: u64,
        /// The mined account's proven balance, in base units.
        pub balance_units: Option<i128>,
        /// Whether RandomX fell back to light mode (no 2 GB dataset).
        pub light: bool,
        pub large_pages: bool,
        pub threads: usize,
        /// Validators in the committee the client is talking to.
        pub validators: usize,
        pub started_unix: u64,
        pub error: Option<String>,
        pub log: Vec<String>,
    }

    impl Status {
        fn new() -> Status {
            Status { phase: "stopped".into(), ..Default::default() }
        }

        fn push_log(&mut self, line: &str) {
            self.log.push(line.to_string());
            if self.log.len() > LOG_KEEP {
                let drop = self.log.len() - LOG_KEEP;
                self.log.drain(..drop);
            }
        }

        /// The snapshot with no session running.
        pub fn default_json() -> String {
            Status::new().to_json()
        }

        pub fn to_json(&self) -> String {
            json!({
                "phase": self.phase,
                "address": self.address,
                "epoch": self.epoch,
                "oneIn": self.one_in,
                "triesPerSecond": self.tries_per_second,
                "found": self.found,
                "taken": self.taken,
                "balance": self.balance_units.map(|u| coins(u)),
                "balanceUnits": self.balance_units.map(|u| u.to_string()),
                "light": self.light,
                "largePages": self.large_pages,
                "threads": self.threads,
                "validators": self.validators,
                "startedUnix": self.started_unix,
                "error": self.error,
                "log": self.log,
            })
            .to_string()
        }
    }

    /// One running mining session. Dropping it does not stop the thread;
    /// call `stop` (the JNI layer owns the single live session).
    pub struct Session {
        stop: Arc<AtomicBool>,
        threads: Arc<AtomicUsize>,
        state: Arc<Mutex<Status>>,
        handle: Option<JoinHandle<()>>,
    }

    impl Session {
        pub fn status(&self) -> Status {
            self.state.lock().unwrap_or_else(|p| p.into_inner()).clone()
        }

        pub fn set_threads(&self, threads: usize) {
            let threads = threads.clamp(1, miner::cores().max(1));
            self.threads.store(threads, Ordering::Relaxed);
            self.state.lock().unwrap_or_else(|p| p.into_inner()).threads = threads;
        }

        /// Asks the loop to stop and waits for it (it notices within
        /// about a fifth of a second, plus the final share flush).
        pub fn stop(mut self) {
            self.stop.store(true, Ordering::Relaxed);
            if let Some(handle) = self.handle.take() {
                let _ = handle.join();
            }
        }
    }

    fn unix_now() -> u64 {
        SystemTime::now().duration_since(UNIX_EPOCH).map_or(0, |d| d.as_secs())
    }

    /// Whether `text` is a well-formed Orien address (64 hex chars) —
    /// the same parse `orien mine` applies to its argument.
    pub fn valid_address(text: &str) -> bool {
        text.trim().parse::<AccountId>().is_ok()
    }

    /// Starts mining for `address` (a public address only — no secret
    /// exists in this app) on `threads` threads. `files_dir` is the app's
    /// private files dir, used for one public file: the followed chain
    /// head (`client-head`), checkpoint-verified public data that lets
    /// the next start skip re-following the whole chain, exactly as the
    /// desktop CLI and the wallet do.
    pub fn start(
        address: &str,
        threads: usize,
        files_dir: PathBuf,
        sink: Option<LogSink>,
    ) -> Result<Session, String> {
        let account: AccountId = address
            .trim()
            .parse()
            .map_err(|_| format!("'{address}' is not a 64-character Orien address"))?;
        let genesis = pinned_genesis()?;
        let threads = threads.clamp(1, miner::cores().max(1));

        let state = Arc::new(Mutex::new(Status::new()));
        {
            let mut st = state.lock().unwrap_or_else(|p| p.into_inner());
            st.phase = "connecting".into();
            st.address = account.to_string();
            st.threads = threads;
            st.started_unix = unix_now();
        }
        let stop = Arc::new(AtomicBool::new(false));
        let thread_count = Arc::new(AtomicUsize::new(threads));

        let (thread_state, thread_stop, thread_threads) =
            (state.clone(), stop.clone(), thread_count.clone());
        let handle = std::thread::spawn(move || {
            let emit = |state: &Arc<Mutex<Status>>, line: String| {
                state.lock().unwrap_or_else(|p| p.into_inner()).push_log(&line);
                if let Some(sink) = &sink {
                    sink(&line);
                }
            };
            // Resume from the remembered head when there is one; a
            // missing or foreign head is ignored by Head::load itself.
            let head_path = files_dir.join("client-head");
            let client = match Head::load(&head_path, &genesis) {
                Some(head) => Client::resume(&genesis, head),
                None => Client::new(&genesis),
            };
            emit(
                &thread_state,
                format!(
                    "mining for {} on {threads} of {} processor cores",
                    account.short(),
                    miner::cores()
                ),
            );
            let mut rounds: u64 = 0;
            miner::run_adjustable(&client, account, &thread_threads, &thread_stop, |client, event| {
                let mut st = thread_state.lock().unwrap_or_else(|p| p.into_inner());
                match event {
                    Event::Epoch { epoch, target } => {
                        st.epoch = epoch;
                        st.one_in = u64::MAX / target.max(1);
                        st.balance_units = client.proven(&account).map(|a| a.balance);
                        st.validators = client.validators();
                        let balance = st.balance_units.map_or(0, |b| b);
                        drop(st);
                        emit(
                            &thread_state,
                            format!(
                                "epoch {epoch}: about one try in {} makes a share; the account holds {}",
                                u64::MAX / target.max(1),
                                coins(balance)
                            ),
                        );
                    }
                    Event::Preparing { epoch } => {
                        st.phase = "warming".into();
                        drop(st);
                        emit(
                            &thread_state,
                            format!("epoch {epoch}: getting RandomX ready (up to a minute, with 2 GB of memory)..."),
                        );
                    }
                    Event::Prepared { light, large_pages, .. } => {
                        st.phase = "mining".into();
                        st.light = light;
                        st.large_pages = large_pages;
                        drop(st);
                        emit(
                            &thread_state,
                            if light {
                                "  ready, in light mode: not enough memory for the full 2 GB, so it mines several times slower".to_string()
                            } else if large_pages {
                                "  ready, in large pages".to_string()
                            } else {
                                "  ready".to_string()
                            },
                        );
                    }
                    Event::Round { tries_per_second, sent, taken } => {
                        st.tries_per_second = tries_per_second;
                        st.found += sent;
                        st.taken += taken;
                        st.balance_units = client.proven(&account).map(|a| a.balance);
                        st.validators = client.validators();
                        if st.phase == "connecting" {
                            st.phase = "mining".into();
                        }
                        let (found, taken) = (st.found, st.taken);
                        drop(st);
                        rounds += 1;
                        // Remember the followed head about once a
                        // minute, so a hard kill loses little.
                        if rounds % 12 == 0 {
                            let _ = client.head().save(&head_path);
                        }
                        let rate = if tries_per_second >= 1e6 {
                            format!("{:.1} million", tries_per_second / 1e6)
                        } else {
                            format!("{}", tries_per_second.round() as u64)
                        };
                        emit(
                            &thread_state,
                            format!("  {rate} tries a second; {found} share(s) found, {taken} taken by validators"),
                        );
                    }
                }
            });
            // Final head save, then the session reads as stopped.
            let _ = client.head().save(&head_path);
            let mut st = thread_state.lock().unwrap_or_else(|p| p.into_inner());
            st.phase = "stopped".into();
            st.tries_per_second = 0.0;
            st.push_log("stopped");
        });

        Ok(Session { stop, threads: thread_count, state, handle: Some(handle) })
    }
}

// ---------------------------------------------------------------------------
// JNI surface: id.wiie.orienminer.MinerBridge (a Kotlin object).
// One live session per process, owned here.
// ---------------------------------------------------------------------------

use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jstring};
use jni::JNIEnv;
use std::sync::Mutex;

static SESSION: Mutex<Option<core::Session>> = Mutex::new(None);

fn with_session<T>(body: impl FnOnce(&mut Option<core::Session>) -> T) -> T {
    let mut slot = SESSION.lock().unwrap_or_else(|p| p.into_inner());
    body(&mut slot)
}

fn json_error(message: &str) -> String {
    serde_json::json!({ "ok": false, "error": message }).to_string()
}

fn jni_string(env: &mut JNIEnv, body: impl FnOnce(&mut JNIEnv) -> String) -> jstring {
    install_panic_hook();
    let text = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| body(env)))
        .unwrap_or_else(|_| json_error("internal error"));
    env.new_string(text)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn read_string(env: &mut JNIEnv, value: &JString) -> String {
    env.get_string(value).map(|s| s.to_string_lossy().into_owned()).unwrap_or_default()
}

/// Java_id_wiie_orienminer_MinerBridge_nativeValidateAddress
/// Whether the text is a well-formed 64-character Orien address.
#[no_mangle]
pub extern "C" fn Java_id_wiie_orienminer_MinerBridge_nativeValidateAddress(
    mut env: JNIEnv,
    _class: JClass,
    address: JString,
) -> jboolean {
    install_panic_hook();
    let address = read_string(&mut env, &address);
    std::panic::catch_unwind(|| core::valid_address(&address))
        .map(|ok| ok as jboolean)
        .unwrap_or(0)
}

/// Java_id_wiie_orienminer_MinerBridge_nativeStartMiner
/// Starts mining for the given public address. Returns a JSON object:
/// {"ok":true} or {"ok":false,"error":"…"}.
#[no_mangle]
pub extern "C" fn Java_id_wiie_orienminer_MinerBridge_nativeStartMiner(
    mut env: JNIEnv,
    _class: JClass,
    address: JString,
    threads: i32,
    files_dir: JString,
) -> jstring {
    jni_string(&mut env, |env| {
        let address = read_string(env, &address);
        let files_dir = read_string(env, &files_dir);
        with_session(|slot| {
            if slot.is_some() {
                return json_error("already mining; stop first");
            }
            match core::start(&address, threads.max(1) as usize, PathBuf::from(files_dir), None) {
                Ok(session) => {
                    *slot = Some(session);
                    serde_json::json!({ "ok": true }).to_string()
                }
                Err(error) => json_error(&error),
            }
        })
    })
}

/// Java_id_wiie_orienminer_MinerBridge_nativeStopMiner
/// Stops the live session, if any. Returns whether one was running.
#[no_mangle]
pub extern "C" fn Java_id_wiie_orienminer_MinerBridge_nativeStopMiner(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    install_panic_hook();
    std::panic::catch_unwind(|| {
        with_session(|slot| match slot.take() {
            Some(session) => {
                session.stop();
                true
            }
            None => false,
        })
    })
    .map(|was| was as jboolean)
    .unwrap_or(0)
}

/// Java_id_wiie_orienminer_MinerBridge_nativeSetThreads
/// Changes the thread count of the live session (takes effect within a
/// few seconds; RandomX stays prepared).
#[no_mangle]
pub extern "C" fn Java_id_wiie_orienminer_MinerBridge_nativeSetThreads(
    _env: JNIEnv,
    _class: JClass,
    threads: i32,
) {
    install_panic_hook();
    let _ = std::panic::catch_unwind(|| {
        with_session(|slot| {
            if let Some(session) = slot.as_ref() {
                session.set_threads(threads.max(1) as usize);
            }
        })
    });
}

/// Java_id_wiie_orienminer_MinerBridge_nativeMinerStatus
/// The session snapshot as JSON (see core::Status::to_json). With no
/// session, a stopped snapshot.
#[no_mangle]
pub extern "C" fn Java_id_wiie_orienminer_MinerBridge_nativeMinerStatus(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    jni_string(&mut env, |_env| {
        with_session(|slot| match slot.as_ref() {
            Some(session) => session.status().to_json(),
            None => core::Status::default_json(),
        })
    })
}
