import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// App version (section 8). versionName = MAJOR.MINOR.PATCH; versionCode = MAJOR*10000 + MINOR*100 + PATCH,
// so every release has a higher code (1.0.0 -> 10000, 1.0.1 -> 10001, 1.2.0 -> 10200). Bump before each release.
val appVersionMajor = 1
val appVersionMinor = 0
val appVersionPatch = 0

// Release signing (section 8): the keystore and its passwords live OUTSIDE the repository.
// Create `keystore.properties` in the project root (git-ignored) with:
//   storeFile=C:/path/outside/the/repo/tijori-release.jks
//   storePassword=…
//   keyAlias=tijori
//   keyPassword=…
// Without it, release builds are signed with the debug key so they can still be installed and
// smoke-tested locally; such an APK must never be published (Play rejects debug-signed bundles).
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val hasReleaseKeystore = keystoreProperties.getProperty("storeFile") != null

android {
    namespace = "com.docvault"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        // Store ID (what Android and Play identify the app by). The Kotlin package / namespace stays
        // com.docvault (the code name); only this ID changed, from "com.docvault" in the preview builds.
        applicationId = "com.rramprasan.tijori"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = appVersionMajor * 10_000 + appVersionMinor * 100 + appVersionPatch
        versionName = "$appVersionMajor.$appVersionMinor.$appVersionPatch"
        // Tests are skipped for now (D7): no testInstrumentationRunner.
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
        }
        release {
            // R8: shrink, optimize and obfuscate code; drop unused resources (section 8).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("keystore.properties not found: release build is signed with the DEBUG key (local testing only).")
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.DEBUG gates debug-only UI; VERSION_NAME is shown in Settings → About.
        buildConfig = true
    }

    // One APK per CPU type (section 12, D100): the bundled text recognizer's native library is
    // ~11 MB per type, so one APK with all of them would be ~54 MB. arm64-v8a = almost every phone
    // since 2017, armeabi-v7a = older 32-bit phones, x86_64 = the emulator. App bundles for the
    // Play Store ignore this and are split per phone by Play itself.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    // Room exports its schema JSON here (keep it under version control for migrations).
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)

    // Navigation (type-safe routes)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager (reminders, section 5)
    implementation(libs.androidx.work.runtime.ktx)

    // DataStore (settings)
    implementation(libs.androidx.datastore.preferences)

    // Biometric (app lock, section 6)
    implementation(libs.androidx.biometric)

    // SQLCipher (encrypted database, section 6)
    implementation(libs.sqlcipher.android)

    // Coil — compose only, no network fetcher
    implementation(libs.coil.compose)

    // Document scanner (section 9, D55): ML Kit inside Google Play services, no INTERNET / CAMERA permission
    implementation(libs.mlkit.document.scanner)

    // Text recognition (section 12, D96): ML Kit with the model bundled in the APK; runs on the device
    implementation(libs.mlkit.text.recognition)

    // Tests are skipped for now (D7): no test dependencies.
}
