import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing: the SAME private keystore as the Orien Wallet lives
// OUTSIDE this project tree (~/.orien-wallet-release/). The build learns
// where it is — and reads the password — only from the environment at
// build time:
//   ORIEN_KEYSTORE_PATH          absolute path to the .jks
//   ORIEN_KEYSTORE_PASSWORD_FILE absolute path to a file whose contents
//                                are the keystore/key password
// No password is ever written into this file or anywhere in the tree.
// build-release-apk.sh (project root) sets both variables.
val releaseKeystorePath: String? = System.getenv("ORIEN_KEYSTORE_PATH")
val releasePasswordFile: String? = System.getenv("ORIEN_KEYSTORE_PASSWORD_FILE")

android {
    namespace = "id.wiie.orienminer"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.wiie.orienminer"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (releaseKeystorePath != null && releasePasswordFile != null) {
                storeFile = File(releaseKeystorePath)
                val pw = File(releasePasswordFile).readText().trim()
                storePassword = pw
                keyAlias = "orien-release"
                keyPassword = pw
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // None. The app is framework Android + the Rust bridge .so only,
    // like the Orien Wallet: no AndroidX, no third-party libraries.
}
