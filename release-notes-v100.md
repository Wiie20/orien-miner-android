# Orien Miner v1.0.0

First release of the standalone Orien Miner for Android — a separate companion app to the Orien Wallet (the wallet itself has no miner in it, by design).

## What's new

- **Mine ORN on your phone** with the official Orien mining engine — the same Rust library (`orien-net`, RandomX included) that the desktop `orien mine` runs. Hourly epochs, shares handed to every validator, exactly like the desktop.
- **Desktop-style dashboard**: status, a big hashrate in tries/second, shares found and taken by validators this session, the current epoch, your balance, session uptime, and the desktop miner's own log lines — under the serif-italic tagline "Built for the Quantum Age".
- **Paste your address and go**: the address field starts empty (you paste it yourself, like the wallet's swap form), with a Paste button. Thread picker 1–8, default 2. The thread count can be changed mid-session.
- **Mining continues with the screen off**: a foreground service shows a live notification with hashrate and shares, and holds a wake lock only while you mine. Optional keep-screen-on toggle for desk use.
- **No secrets anywhere**: mining needs only your public address — there is no seed phrase, no private key and no PIN in this app, nothing to steal and nothing to back up.

## Honest notes

- Mining is heavy work: expect heat and fast battery drain — mine plugged in. RandomX uses ~2 GB of RAM for its full dataset; on a phone that cannot spare it, the official library falls back to light mode and mines several times slower.
- Not yet tested on a real phone — the mining engine is verified end-to-end on the build machine (the same bridge code, run against the live validators: epoch followed, balance read, RandomX ready, tries/second lines flowing). The phone is the real test for hashrate and thermals.
- UNOFFICIAL: a community app, not made or endorsed by Gnosys Labs or the Orien project.

## Verify the download

- APK: `orien-miner-release-v100.apk`
- SHA-256: `0234f0c0b72c3ca5b2022d80b53d7c869cd496474145acf2e187df6f29a9ba1e`
- Signing certificate SHA-256 (same signer as the Orien Wallet):
  `fa04599fe3bca4192d4684fbdee7d93e652d77f338bd7a6d7bd7d96da861d40b`
