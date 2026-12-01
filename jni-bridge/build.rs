//! Link glue for the Android build.
//!
//! randomx-rs links the RandomX C++ library and asks for a dynamic
//! `stdc++`. On Android that name is a 13-symbol ABI stub — fine for
//! the ABI symbols, but the C++ standard library RandomX actually uses
//! (std::thread, std::mutex, …) must be linked statically from the
//! NDK's libc++_static / libc++abi. RandomX's a64 JIT also calls
//! __clear_cache, which Bionic does not export; it comes from the
//! NDK's compiler-rt builtins archive.
//!
//! The three archives are linked from `android-libs/` — a directory of
//! symlinks into the NDK that build-android.sh prepares. A dedicated
//! directory matters: pointing the linker at the sysroot's lib dir
//! itself makes -lc/-lm/-ldl resolve to the STATIC libc.a/libm.a/
//! libdl.a that also live there, binding Bionic statically into the
//! .so. With only the three archives in reach, -lc and friends fall
//! through to the API-level dynamic stubs, exactly as the wallet's
//! .so links. Host builds (the harness) are untouched.

fn main() {
    let target = std::env::var("TARGET").unwrap_or_default();
    if target == "aarch64-linux-android" {
        let manifest = std::env::var("CARGO_MANIFEST_DIR").expect("cargo sets CARGO_MANIFEST_DIR");
        println!("cargo:rustc-link-search=native={manifest}/android-libs");
        println!("cargo:rustc-link-lib=static=c++_static");
        println!("cargo:rustc-link-lib=static=c++abi");
        println!("cargo:rustc-link-lib=static=clang_rt.builtins-aarch64-android");
    }
}
