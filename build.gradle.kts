// ClipVault root build file.
// Plugins are declared here (apply false) and applied per-module.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

/**
 * Convenience aggregator used by CI: `gradle verifyProject`.
 * It simply resolves both build variants' compile classpaths so a broken
 * dependency (e.g. an unreachable JitPack artifact) fails fast and loudly.
 */
tasks.register("verifyProject") {
    group = "verification"
    description = "Resolves the debug classpath and assembles the debug APK."
    dependsOn(":app:assembleDebug")
}
