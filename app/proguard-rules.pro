# ============================================================================
# ClipVault ProGuard / R8 rules
# ============================================================================

# ---------------------------------------------------------------------------
# youtubedl-android: the library reflects over its bundled Python runtime and
# Jackson model classes must stay intact.
# ---------------------------------------------------------------------------
-keep class com.yausername.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }
-keep class org.apache.commons.io.** { *; }
-dontwarn com.yausername.**

# Jackson (used by youtubedl-android to parse yt-dlp JSON)
-keep class com.fasterxml.jackson.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontwarn com.fasterxml.jackson.**

# ---------------------------------------------------------------------------
# Kotlinx Serialization
# ---------------------------------------------------------------------------
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.clipvault.app.**$$serializer { *; }
-keepclassmembers class com.clipvault.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.clipvault.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---------------------------------------------------------------------------
# Room
# ---------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# ---------------------------------------------------------------------------
# OkHttp
# ---------------------------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---------------------------------------------------------------------------
# General hygiene
# ---------------------------------------------------------------------------
-keep class com.clipvault.app.data.model.** { *; }
-keepnames class com.clipvault.app.service.DownloadService
-keepnames class com.clipvault.app.MainActivity
-keepnames class com.clipvault.app.ClipVaultApp
