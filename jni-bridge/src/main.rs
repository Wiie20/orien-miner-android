//! Host harness for the Orien Miner bridge core: runs the exact Rust code
//! the Android app runs (same `core::start`, same official
//! `orien_net::miner::run_adjustable`), printing the desktop miner's log
//! lines as they come, so the engine can be verified on this machine
//! against the live validators before — and independently of — the phone.
//!
//! Usage: miner-harness <address> [threads] [seconds] [files-dir]
//! With seconds = 0 it runs until killed. On exit it prints the final
//! status JSON.

use orien_miner_bridge::core;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{Duration, Instant};

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let address = args.get(1).map(String::as_str).unwrap_or("");
    let threads: usize = args.get(2).and_then(|s| s.parse().ok()).unwrap_or(2);
    let seconds: u64 = args.get(3).and_then(|s| s.parse().ok()).unwrap_or(0);
    let files_dir = args
        .get(4)
        .map(PathBuf::from)
        .unwrap_or_else(|| std::env::temp_dir().join("orien-miner-harness"));
    std::fs::create_dir_all(&files_dir).expect("create files dir");

    if !core::valid_address(address) {
        eprintln!("'{address}' is not a 64-character Orien address");
        std::process::exit(2);
    }

    let sink: core::LogSink = Arc::new(|line: &str| println!("{line}"));
    let session = match core::start(address, threads, files_dir, Some(sink)) {
        Ok(session) => session,
        Err(error) => {
            eprintln!("start failed: {error}");
            std::process::exit(1);
        }
    };

    let started = Instant::now();
    loop {
        std::thread::sleep(Duration::from_secs(1));
        if seconds > 0 && started.elapsed().as_secs() >= seconds {
            break;
        }
        if session.status().phase == "stopped" {
            break;
        }
    }

    let status = session.status();
    println!("--- final status ---");
    println!("{}", status.to_json());
    session.stop();
}
