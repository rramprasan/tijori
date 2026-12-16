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
// See docs/RELEASING.md. Without it, any release build (assembleRelease, bundleRelease, …) FAILS,
// so a debug-signed APK can't be published by accident. To smoke-test a release build locally
// without the real key, opt in explicitly:  ./gradlew assembleRelease -PallowDebugSigning=true
// Such an APK must never be published (Play rejects debug-signed bundles, and phones can't update
// from it to a properly signed build).
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val hasReleaseKeystore = keystoreProperties.getProperty("storeFile") != null
val allowDebugSigning = providers.gradleProperty("allowDebugSigning").orNull.toBoolean()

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
        // Unit tests of plain Kotlin only (D190), nothing on a device: no testInstrumentationRunner.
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
            signingConfig = when {
                hasReleaseKeystore -> signingConfigs.getByName("release")
                allowDebugSigning -> {
                    logger.warn("-PallowDebugSigning=true: release build is signed with the DEBUG key (local testing only, never publish it).")
                    signingConfigs.getByName("debug")
                }
                else -> null // checkReleaseSigning (below) stops the build before anything is packaged.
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
    // Play Store don't need this: Play splits them per phone itself. AGP can't build a bundle while
    // ABI splits are on (issuetracker.google.com/402800800), so they're turned off when a bundle
    // task is requested; build APKs and the bundle in separate Gradle runs.
    val buildingBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
    splits {
        abi {
            isEnable = !buildingBundle
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
}

// Fails every release build early when there is no release keystore (see "Release signing" above).
val checkReleaseSigning by tasks.registering {
    group = "verification"
    description = "Fails the release build when keystore.properties is missing (unless -PallowDebugSigning=true)."
    val signingOk = hasReleaseKeystore || allowDebugSigning
    doLast {
        if (!signingOk) {
            throw GradleException(
                "Release signing is not set up: keystore.properties was not found in the project root.\n" +
                    "Create it as described in docs/RELEASING.md, or, for a local test build only, " +
                    "run with -PallowDebugSigning=true to sign with the debug key.",
            )
        }
    }
}
// Hooked to the tasks that shrink, package and sign a release APK / bundle (not to preReleaseBuild,
// so `./gradlew test`, which also compiles the release variant for unit tests, still works).
val releaseOutputTasks = setOf("minifyReleaseWithR8", "packageRelease", "packageReleaseBundle", "signReleaseBundle")
tasks.matching { it.name in releaseOutputTasks }.configureEach { dependsOn(checkReleaseSigning) }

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

    // Unit tests of plain Kotlin (D190); never part of the app
    testImplementation(libs.junit)
}
