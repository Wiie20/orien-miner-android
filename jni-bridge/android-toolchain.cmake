# CMake toolchain wrapper for building RandomX (via randomx-rs) for
# Android arm64 with the NDK laid out under the wallet project's
# toolchain/. Pins the ABI / API level / STL, then defers to the NDK's
# own toolchain file. c++_static: the C++ runtime is linked statically
# into the final .so (see build.rs), so the app ships no extra .so and
# never depends on the device's minimal system libstdc++.
set(ANDROID_ABI "arm64-v8a")
set(ANDROID_PLATFORM "android-26")
set(ANDROID_STL "c++_static")
set(ANDROID_TOOLCHAIN "clang")
include("/home/hatch/workspace/orien-wallet-apk/toolchain/android-ndk-r27b/build/cmake/android.toolchain.cmake")
