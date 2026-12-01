# Orien Miner for Android (Unofficial)

> ## ⚠️ UNOFFICIAL
> **This is an unofficial Orien miner.** It is an unofficial, community-made project, built independently by a community member. It is **not** created, endorsed, sponsored, or approved by Gnosys Labs or the Orien project, and it is not distributed through any official Orien channel.
>
> The only official Orien software is published by the Orien team at [orien.network](https://orien.network). If you did not get this app from this GitHub repository, do not trust it.
>
> Use at your own risk — read the [Honest warnings](#honest-warnings--read-these) before mining.

A standalone Android miner for **Orien (ORN)** — the blockless, hash-based-signature Layer-1 from Gnosys Labs ([orien.network](https://orien.network)). It is a **separate companion app** to the unofficial [Orien Wallet for Android](https://github.com/Wiie20/orien-wallet-android): the wallet contains no mining code, and this miner contains no wallet code.

The mining engine is the **official Orien Rust library** (`orien-net` with its mining half enabled — RandomX included), the same code the desktop `orien mine` runs, called through a small JNI bridge (`jni-bridge/`). Nothing about the proof-of-work is re-implemented: hourly epochs, the seed and target come from checkpoints the client verifies itself, and every share found is handed to every validator, exactly as on the desktop.

## What it does

- **Mine to any Orien address** — paste an address, pick 1–8 threads (default 2), tap Start. The address field starts empty on purpose: you paste it yourself.
- **Desktop-style dashboard** — status, a big hashrate in tries/second, shares found / taken by validators this session, the current epoch and its share odds, the mined account's balance, session uptime, and the desktop miner's own log lines.
- **Keeps mining with the screen off** — a foreground service with a live status notification (hashrate + shares) and a wake lock held only while a session runs.
- **Full RandomX** — the real 2 GB dataset, like the desktop (with the official library's light-mode fallback on devices that cannot hold it).
- **Keep-screen-on toggle** for desk use.

## No secrets, by design

Mining needs no key: `orien mine <address>` takes a public address, and so does this app. There is **no seed phrase, no private key and no PIN anywhere in it** — nothing to steal and nothing to back up. The only file the app keeps is the followed chain head (`client-head`): public, checkpoint-verified data that lets the next start skip re-following the whole chain, the same trick the desktop CLI uses. Permissions: INTERNET, FOREGROUND_SERVICE (+DATA_SYNC), POST_NOTIFICATIONS, WAKE_LOCK. `allowBackup=false`.

## Download

Grab the APK from **[Releases](../../releases)**.

Verify what you downloaded:

- SHA-256 of `orien-miner-release-v100.apk`: `0234f0c0b72c3ca5b2022d80b53d7c869cd496474145acf2e187df6f29a9ba1e`
- Signing certificate SHA-256 (the same signer as the Orien Wallet; must match on every release):
  `fa04599fe3bca4192d4684fbdee7d93e652d77f338bd7a6d7bd7d96da861d40b`

## Honest warnings — read these

- **Heat and battery.** Mining is sustained full-load work. A phone will get hot and drain fast; mine plugged in, and expect thermal throttling to cap the hashrate. RandomX wants ~2 GB of RAM for its dataset — on a phone that cannot spare it, the official library falls back to light mode and mines several times slower.
- **The network itself is young.** All four Orien validators currently run on **one physical host**. ORN has no listing and no market price guarantee; mined ORN is worth what the swap board says, possibly nothing.
- **Unofficial.** This is a community project, not a Gnosys Labs product.

## Building

The build mirrors the wallet project's arrangement (shared toolchain on the build machine, signing keystore outside the tree):

- `jni-bridge/build-android.sh` — cross-compiles the Rust bridge (with RandomX's C++ built for arm64 via the NDK toolchain wrapper in `jni-bridge/android-toolchain.cmake`).
- `build-release-apk.sh` — bridge + signed release APK (`orien-miner-release-v100.apk`).
- `jni-bridge/src/main.rs` — a host harness that runs the *same* bridge core on the build machine against the live validators (used to verify the engine end-to-end: epoch, balance, RandomX ready, tries/second lines).

Protocol and design notes live in [PROTOCOL.md](PROTOCOL.md).
