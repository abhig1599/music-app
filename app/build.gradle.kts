plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi") version "1.26.0"
}

// The version comes from the release tag (v0.2.0 builds 0.2.0, see .github/workflows/android.yml). A build made on a computer
// is "-dev": older than the release of the same number, so it is offered that release too.
val appVersion = (findProperty("appVersion") as String?)?.takeIf { it.isNotBlank() } ?: "0.2.0-dev"
/** Goes up with the version: 0.2.0 is 20099, 0.2.0-test.3 is 20003. Android refuses to install a lower one over a higher one. */
fun codeOf(v: String): Int {
    val (a, b, c) = (v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)).take(3)
    val last = if ('-' !in v) 99 else (Regex("(\\d+)$").find(v)?.value?.toInt() ?: 0).coerceAtMost(98)
    return a * 1_000_000 + b * 10_000 + c * 100 + last
}

android {
    namespace = "com.abhi.musicapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.abhi.musicapp"
        minSdk = 26
        targetSdk = 34
        versionCode = codeOf(appVersion)
        versionName = appVersion
        // The per-deck PCM capture tap exists ONLY in builds invoked with -PpcmTap=true (the emulator transition
        // smoke). Every candidate APK is built without it: no tap in the audio chain, nothing to arm, nothing to inherit.
        // Native code (the download engine's Python) only for real phones (arm) and the CI emulator (x86_64).
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        buildConfigField("boolean", "PCM_TAP", project.hasProperty("pcmTap").toString())
    }

    // Fixed debug key (private repo, debug build only) so later debug APKs install over earlier ones.
    // cand-0.1.0 was signed with a throwaway per-run key: that one build must be uninstalled once first.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        // Debug builds install as a SEPARATE app (com.abhi.musicapp.test, label "Music App Test") so they
        // coexist with the already-installed cand-0.1.0 app and never touch its data.
        debug {
            applicationIdSuffix = ".test"
            resValue("string", "app_name", "Just Music")
        }
        release {
            resValue("string", "app_name", "Just Music")
            isMinifyEnabled = false
        }
    }
    // yt-dlp's bundled Python ships as native libraries that must be extracted on install.
    packaging { jniLibs { useLegacyPackaging = true } }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Surface the synthetic mix-QA table (MixQualityHarnessTest prints MIXQA lines) in CI logs.
            all {
                it.testLogging.showStandardStreams = true
            }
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
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    // Group play: QR code on the host screen so phones without the app can open the web player (Apache-2.0).
    implementation("com.google.zxing:core:3.5.3")
    // YouTube playlist download engine: yt-dlp (self-updated from its GitHub releases at runtime) on a bundled
    // Python, via youtubedl-android (GPL-3.0, see licenses/). Used only behind download/DownloadEngine.kt.
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    // Read Doc: PDF text extraction on the phone (Apache-2.0), so documents can be read with no API key.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
}

// Use Maven Central's canonical artifact endpoint for Robolectric's runtime SDK resolver.
// Gradle dependency repositories do not configure that separate downloader.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
}
