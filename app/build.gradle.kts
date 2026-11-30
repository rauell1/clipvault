import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// ---------------------------------------------------------------------------
// Release signing.
//
// Signing material is NEVER committed. It comes from either:
//   1. A keystore.properties file at the repository root (local builds), or
//   2. Environment variables injected from GitHub Actions secrets:
//        KEYSTORE_PATH / KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
//
// If nothing is configured the release variant simply falls back to the debug
// signing config so that `assembleRelease` still produces an installable APK.
// ---------------------------------------------------------------------------
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun envOrProperty(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }

fun resolveKeystoreFile(): File? {
    val explicitPath = envOrProperty("KEYSTORE_PATH", "storeFile") ?: return null
    val file = rootProject.file(explicitPath)
    return file.takeIf { it.exists() }
}

val releaseKeystoreFile: File? = resolveKeystoreFile()
val hasReleaseSigning: Boolean =
    releaseKeystoreFile != null &&
        !envOrProperty("KEYSTORE_PASSWORD", "storePassword").isNullOrBlank() &&
        !envOrProperty("KEY_ALIAS", "keyAlias").isNullOrBlank() &&
        !envOrProperty("KEY_PASSWORD", "keyPassword").isNullOrBlank()

android {
    namespace = "com.clipvault.app"
    compileSdk = 35

    // ---------------------------------------------------------------------------
    // Distribution channel.
    //
    //   github (default) : this repository's Releases. Full feature set.
    //   play             : Google Play App Bundle. YouTube extraction is compiled
    //                      OUT because Play policy forbids it; the APK is also
    //                      signed by Play App Signing rather than by us.
    //
    //   gradle :app:assembleRelease             -> GitHub APKs
    //   gradle :app:bundleRelease -Pdistribution=play   -> Play AAB
    // ---------------------------------------------------------------------------
    val distribution = (project.findProperty("distribution") as String?)?.lowercase() ?: "github"
    val isPlayDistribution = distribution == "play"

    defaultConfig {
        applicationId = "com.clipvault.app"
        minSdk = 26
        targetSdk = 35
        // Overridable by CI so a tag (v1.2.3) becomes the version baked into the APK:
        //   gradle assembleRelease -PversionName=1.2.3 -PversionCode=10203
        val resolvedVersionName = (project.findProperty("versionName") as String?)
            ?.takeIf { it.isNotBlank() }
            ?: "1.0.0"
        val resolvedVersionCode = ((project.findProperty("versionCode") as String?)?.toIntOrNull())
            ?: 1
        versionName = resolvedVersionName
        versionCode = resolvedVersionCode

        vectorDrawables.useSupportLibrary = true

        // ----- GitHub release channel baked into BuildConfig -----------------
        val githubOwner = (project.findProperty("githubOwner") as String?)
            ?.takeIf { it.isNotBlank() }
            ?: "YOUR_GITHUB_USERNAME"
        val githubRepo = (project.findProperty("githubRepo") as String?)
            ?.takeIf { it.isNotBlank() }
            ?: "clipvault"

        buildConfigField("String", "GITHUB_OWNER", "\"$githubOwner\"")
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
        buildConfigField("String", "YTDLP_VERSION", "\"${libs.versions.youtubedlAndroid.get()}\"")
        // Google Play policy forbids YouTube downloading, so -Pdistribution=play
        // compiles YouTube support out entirely. Default (GitHub) keeps it.
        buildConfigField("boolean", "ENABLE_YOUTUBE", "${!isPlayDistribution}")
        buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"$distribution\"")

        // ABI filtering is done by the `splits` block below. Do NOT also set
        // ndk.abiFilters here: AGP rejects the combination with ABI splits.
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = envOrProperty("KEYSTORE_PASSWORD", "storePassword")
                keyAlias = envOrProperty("KEY_ALIAS", "keyAlias")
                keyPassword = envOrProperty("KEY_PASSWORD", "keyPassword")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                // Allows `assembleRelease` to be exercised without secrets.
                signingConfigs.getByName("debug")
            }
        }
    }

    /**
     * ABI splits.
     *  - ClipVault-vX-arm64-v8a.apk   : compact, covers every modern phone
     *  - ClipVault-vX-universal.apk   : fallback containing arm64-v8a + armeabi-v7a
     * The APKs are renamed by the release workflow.
     */
    splits {
        abi {
            // App Bundles are device-split by Play itself; ABI splits only apply
            // to the GitHub APK channel.
            isEnable = !isPlayDistribution
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    // -----------------------------------------------------------------------
    // CRITICAL: youtubedl-android ships Python/FFmpeg/aria2c as packed `.so`
    // files that are unzipped at runtime. They must be stored uncompressed and
    // extracted to the native library dir, hence legacy packaging + extractNativeLibs.
    // -----------------------------------------------------------------------
    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += setOf("**/*.so")
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
        warningsAsErrors = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    jvmToolchain(17)
}

ksp {
    arg("room.incremental", "true")
}

dependencies {
    // --- Compose -----------------------------------------------------------
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.runtime.livedata)
    debugImplementation(libs.compose.ui.tooling)

    // --- AndroidX core / lifecycle / navigation ----------------------------
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    // --- Room (download history) -------------------------------------------
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // --- DataStore (settings) ----------------------------------------------
    implementation(libs.androidx.datastore.preferences)

    // --- Networking / serialization ----------------------------------------
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // --- Images ------------------------------------------------------------
    implementation(libs.coil.compose)

    // --- Native media engine ------------------------------------------------
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.youtubedl.aria2c)
}

/**
 * Copy the ABI-split APKs to a flat, predictable location used by CI:
 *   app/build/outputs/apks/
 */
tasks.register<Copy>("collectApks") {
    group = "build"
    description = "Collects ABI-split APKs into app/build/outputs/apks."
    dependsOn("assembleRelease", "assembleDebug")
    from(layout.buildDirectory.dir("outputs/apk"))
    include("**/*.apk")
    into(layout.buildDirectory.dir("outputs/apks"))
    eachFile {
        // outputs/apk/release/app-arm64-v8a-release.apk -> apk-release-app-arm64-v8a.apk
        path = buildString {
            append("apk-")
            append(path.replace('/', '-'))
        }
    }
    includeEmptyDirs = false
}
