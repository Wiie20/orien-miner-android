# Orien Miner for Android — protocol & design notes

How this app is put together and why. Companion to the wallet project's
PROTOCOL.md; section numbers here are this document's own.

## 1. What this app is

A standalone Android miner for Orien (ORN), ordered by the owner on
2 Dec 2026 ("Bikinin apk orien miner", "Tampilan samain ama yg di
dekstop") as the separate project the wallet's no-miner rule always
required a fresh order for. It is NOT a wallet feature: the wallet app
contains no mining code, this app contains no wallet code. Own package
(`id.wiie.orienminer`), own repo, own release line (v1.0.0, versionCode
1). Signed with the same release key as the wallet, so both apps carry
one signer.

## 2. The engine is upstream's, unmodified

`jni-bridge/` is a small Rust crate whose only real job is to own a
session around `orien_net::miner::run_adjustable` — the same function
the desktop CLI's `orien mine` runs — and to render its `Event`s
(Epoch / Preparing / Prepared / Round) into a JSON status the Kotlin
side polls. It links `orien-net` and `orien-ledger` with their DEFAULT
features, i.e. RandomX ON — the exact opposite of the wallet bridge,
which turns RandomX off. The upstream source is copied verbatim into
`orien-src/` (as in the wallet project); nothing in it is patched.

Consequences inherited from upstream, deliberately:

- The epoch seed and target come from checkpoints the client verifies
  itself (`client.follow()` inside the mining loop).
- Shares are submitted to every validator (`client.submit_share`).
- RandomX prepares the full 2 GB dataset per epoch seed and falls back
  to light mode by itself when memory is short (`Prepared::for_mining`).
- Thread-count changes apply live (`run_adjustable` + an AtomicUsize).

## 3. No secrets

Mining is public-address work. The app has no seed phrase, no private
key, no PIN, no account. The address is typed/pasted by the user at
each cold start — the field starts EMPTY (owner's correction, 2 Dec
2026, the same "biarin paste sendiri" rule as the wallet's swap form)
and is not persisted. The only file the bridge writes is
`<filesDir>/client-head`, the followed chain head: public,
checkpoint-verified data (Head::load validates the network id), saved
about once a minute during mining and once at stop, so the next start
does not re-follow ~400 hourly checkpoints.

SharedPreferences hold only the thread choice and the keep-screen-on
toggle — never the address.

## 4. Android shape

- `MinerBridge` (Kotlin object) — the five JNI calls. All return JSON
  or primitives; every export is panic-contained like the wallet's.
- `MinerService` — foreground service (type dataSync) that owns the
  session: starts/stops the native loop on its handler thread, polls
  the status every 2 s, publishes to `MinerHub`, refreshes the
  notification (hashrate + session shares), and holds a PARTIAL_WAKE_LOCK
  only while a session runs (12 h safety cap).
- `MainActivity` — one dashboard, programmatic views, the wallet's UNGU
  palette and serif display type: status dot + label, serif-italic
  tagline "Built for the Quantum Age", the hashrate at 56 sp serif,
  a stats card (shares found / taken, epoch, balance), the desktop log
  lines, a big Start/Stop pill, the address card (empty field + Paste),
  and the settings card (thread chips 1–8, default 2; keep-screen-on).
- Permissions: INTERNET, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC,
  POST_NOTIFICATIONS, WAKE_LOCK. allowBackup=false. No logging of any
  address beyond what the dashboard itself shows.

## 5. RandomX on Android — the build problem and its fix

`randomx-rs` builds RandomX's C++ with cmake. Cross-compiling needed
two pieces, both in `jni-bridge/`:

- `android-toolchain.cmake` — a wrapper that pins ANDROID_ABI=arm64-v8a,
  ANDROID_PLATFORM=android-26, ANDROID_STL=c++_static and then includes
  the NDK's own toolchain file, handed to the cmake crate via the
  `CMAKE_TOOLCHAIN_FILE` env vars in `build-android.sh`. With it,
  cmake's CMAKE_SYSTEM_PROCESSOR is aarch64, so RandomX's CMake takes
  its ARMv8 path (-march=armv8-a+crypto, a64 JIT sources).
- `build.rs` — randomx-rs asks for a dynamic `stdc++`; on Android that
  resolves to the device's minimal system libstdc++, which lacks the
  C++ standard library RandomX uses. The bridge's build script links
  the NDK's `libc++_static` and `libc++abi` from the sysroot instead,
  so the shipped .so is self-contained.

## 6. Verification (v1.0.0)

There is no Android emulator or device in the build VM, so the engine
is verified where it can be: `jni-bridge/src/main.rs` is a host harness
that drives the SAME bridge core (same `core::start`, same upstream
loop) on the build machine against the live validators. Recorded run,
2 Dec 2026, 2 threads, the owner's mining address: chain followed to
epoch 409, balance read from the validators (118.378017249 ORN, the
account's true balance), RandomX prepared in full mode ("ready", ~2.4
GB RSS), and per-round "N tries a second; F found, T taken" lines
flowing (rates in the log are depressed by the build VM's contention —
the desktop miner and this build shared ~1.5 vCPUs). The dashboard is
shown to the owner as an honestly-labelled spec render.

Open on-device unknowns, stated plainly: real-phone hashrate and
thermals; RandomX's aarch64 JIT under Android's W^X policy at
targetSdk 34 (upstream supports Android/aarch64, but this exact
combination is unproven until a phone runs it); foreground-service
behaviour across OEM battery managers.
