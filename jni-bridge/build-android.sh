#!/bin/bash
# Build liborien_miner_bridge.so for aarch64-linux-android (release).
# Same toolchain env as the wallet bridge's build-android.sh (shared
# toolchain under the wallet project), plus the cmake toolchain file
# randomx-rs needs so its RandomX C++ build targets arm64 Android
# instead of this host.
set -e
BASE=/home/hatch/workspace/orien-miner-apk
WALLET=/home/hatch/workspace/orien-wallet-apk
NDK=$WALLET/toolchain/android-ndk-r27b
LLVM=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
export RUSTUP_HOME=$WALLET/toolchain/rustup
export CARGO_HOME=$WALLET/toolchain/cargo
export PATH=$CARGO_HOME/bin:$PATH
export CC_aarch64_linux_android=$LLVM/aarch64-linux-android26-clang
export CXX_aarch64_linux_android=$LLVM/aarch64-linux-android26-clang++
export AR_aarch64_linux_android=$LLVM/llvm-ar
export CFLAGS_aarch64_linux_android="-DANDROID"
export CXXFLAGS_aarch64_linux_android="-DANDROID"
export CMAKE_TOOLCHAIN_FILE=$BASE/jni-bridge/android-toolchain.cmake
export CMAKE_TOOLCHAIN_FILE_aarch64_linux_android=$BASE/jni-bridge/android-toolchain.cmake
cd $BASE/jni-bridge
# Prepare android-libs/: symlinks to ONLY the three NDK archives the
# bridge links statically (see build.rs for why a bare sysroot -L is
# wrong — it would bind Bionic statically via its libc.a).
mkdir -p android-libs
ln -sf $NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_static.a android-libs/
ln -sf $NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++abi.a android-libs/
ln -sf $NDK/toolchains/llvm/prebuilt/linux-x86_64/lib/clang/18/lib/linux/libclang_rt.builtins-aarch64-android.a android-libs/
# --lib only: the miner-harness bin is a host tool and is not built
# for Android.
cargo build --release --target aarch64-linux-android --lib "$@"
ls -la target/aarch64-linux-android/release/liborien_miner_bridge.so
