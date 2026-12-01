#!/bin/bash
# Build the Orien Miner RELEASE APK (v1.0.0) on this VM.
#
# Same arrangement as the Orien Wallet's release build:
#   - the Rust bridge is rebuilt for Android first, so the packaged .so
#     always matches the current jni-bridge source (RandomX included);
#   - release signing reads the private keystore that lives OUTSIDE this
#     project tree (~/.orien-wallet-release/, dir 700 / files 600) — the
#     SAME keystore as the wallet, so both apps carry the same signer.
#     The keystore path and the password FILE path are handed to Gradle
#     via the environment; the password itself is never written into
#     this tree (app/app/build.gradle.kts reads it from that file).
set -e
BASE=/home/hatch/workspace/orien-miner-apk
WALLET=/home/hatch/workspace/orien-wallet-apk
export JAVA_HOME=$WALLET/toolchain/jdk
export ANDROID_HOME=$WALLET/toolchain/android-sdk
# Own GRADLE_USER_HOME (seeded from the wallet toolchain's): the
# shared one is a single-writer cache; other builds hold its lock.
export GRADLE_USER_HOME=$BASE/toolchain/gradle-home
export GRADLE_OPTS="-Djava.net.preferIPv4Stack=true -Djava.net.preferIPv6Addresses=false"
export ORIEN_KEYSTORE_PATH=$HOME/.orien-wallet-release/orien-release.jks
export ORIEN_KEYSTORE_PASSWORD_FILE=$HOME/.orien-wallet-release/keystore-password.txt

# 1. Rebuild the JNI bridge for aarch64-linux-android (release).
$BASE/jni-bridge/build-android.sh

# 2. Package the fresh .so.
SO=$BASE/jni-bridge/target/aarch64-linux-android/release/liborien_miner_bridge.so
mkdir -p $BASE/app/app/src/main/jniLibs/arm64-v8a
cp "$SO" $BASE/app/app/src/main/jniLibs/arm64-v8a/
echo "packaging liborien_miner_bridge.so ($(stat -c%s "$SO") bytes)"

# 3. Signed release build.
cd $BASE/app
$WALLET/toolchain/gradle/bin/gradle assembleRelease --no-daemon -Djava.net.preferIPv4Stack=true "$@"
cp app/build/outputs/apk/release/app-release.apk $BASE/orien-miner-release-v100.apk
ls -la $BASE/orien-miner-release-v100.apk
