package com.clipvault.app.updater

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.clipvault.app.BuildConfig
import com.clipvault.app.data.model.GitHubAsset
import com.clipvault.app.data.model.GitHubRelease
import com.clipvault.app.data.model.ReleaseInfo
import com.clipvault.app.data.model.SemVer
import com.clipvault.app.engine.MediaIntents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Self-update straight from GitHub Releases — the app's only "distribution"
 * channel. No backend, no analytics.
 *
 * Asset selection order:
 *   1. an APK whose name contains this device's primary ABI (arm64-v8a / armeabi-v7a)
 *   2. the `universal` APK
 *   3. any `*.apk`
 */
class GitHubReleaseUpdater(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    data class UpdateCheck(
        val currentVersion: String,
        val latestVersion: String,
        val release: ReleaseInfo?,
        val updateAvailable: Boolean,
        val error: String? = null,
    )

    /** Queries `releases/latest` for [owner]/[repo]. */
    suspend fun checkForUpdate(owner: String, repo: String): UpdateCheck = withContext(Dispatchers.IO) {
        val currentVersion = currentVersionName()
        try {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$owner/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "ClipVault/${currentVersion}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        404 -> "No published release found for $owner/$repo."
                        403 -> "GitHub rate limit reached. Try again later."
                        else -> "GitHub returned HTTP ${response.code}."
                    }
                    return@withContext UpdateCheck(
                        currentVersion = currentVersion,
                        latestVersion = currentVersion,
                        release = null,
                        updateAvailable = false,
                        error = hint,
                    )
                }
                val body = response.body?.string().orEmpty()
                val release = json.decodeFromString(GitHubRelease.serializer(), body)
                val version = normalizeVersion(release.tagName.ifBlank { release.name })
                val info = release.toReleaseInfo(version)
                UpdateCheck(
                    currentVersion = currentVersion,
                    latestVersion = version,
                    release = info,
                    updateAvailable = SemVer.isNewer(version, currentVersion) && info.hasApk,
                )
            }
        } catch (throwable: Throwable) {
            Log.w(TAG, "Update check failed", throwable)
            UpdateCheck(
                currentVersion = currentVersion,
                latestVersion = currentVersion,
                release = null,
                updateAvailable = false,
                error = throwable.message ?: "Could not reach GitHub.",
            )
        }
    }

    /** Downloads the best APK for this device into cache/updates. */
    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (percent: Int, downloaded: Long, total: Long) -> Unit = { _, _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = release.apkUrl ?: error("This release does not contain an APK.")
            val targetDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous artifacts so cache never grows without bound.
            targetDir.listFiles()?.forEach { it.delete() }
            val target = File(targetDir, release.apkName ?: "ClipVault-${release.version}-update.apk")

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ClipVault")
                .header("Accept", "application/octet-stream")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Download failed (HTTP ${response.code}).")
                val body = response.body ?: error("Empty response from GitHub.")
                val total = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var downloaded = 0L
                        var lastPercent = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val percent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent, downloaded, total)
                                }
                            }
                        }
                        onProgress(100, downloaded, total)
                    }
                }
            }

            validateDownloadedApk(target, release)
            target
        }
    }

    /**
     * A truncated download or a captive-portal HTML page must never reach the
     * package installer. Parsing the archive is the cheapest real check: if
     * PackageManager cannot read a package name out of it, it is not an APK.
     */
    private fun validateDownloadedApk(target: File, release: ReleaseInfo) {
        fun reject(reason: String): Nothing {
            target.delete()
            error(reason)
        }

        if (!target.exists()) reject("The update download was lost before it finished.")
        if (target.length() < MIN_APK_BYTES) {
            reject("The downloaded file is too small to be an APK (${target.length()} bytes).")
        }
        val expected = release.apkSizeBytes
        if (expected > 0 && target.length() != expected) {
            reject("The download is incomplete (${target.length()} of $expected bytes). Try again.")
        }

        val archive = context.packageManager
            .getPackageArchiveInfo(target.absolutePath, 0)
            ?: reject("The downloaded file is not a valid Android package.")
        if (archive.packageName != context.packageName) {
            reject("That update belongs to a different app (${archive.packageName}).")
        }
    }

    /** True when the app may prompt the package installer. */
    fun canRequestPackageInstalls(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** Sends the user to the "install unknown apps" screen for ClipVault. */
    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    /**
     * Launches the system package installer for a downloaded APK.
     *
     * Before handing off we compare the APK's signing certificate with the one
     * this build was signed with. Android would reject a mismatch anyway, but
     * only with a generic "App not installed" dialog — this produces a message
     * that actually tells the user what to do (download from the Releases page
     * manually, or pick a build signed with the same key).
     */
    fun install(apkFile: File, host: Context = context): Result<Unit> = runCatching {
        require(apkFile.exists()) { "APK not found." }

        val archive = context.packageManager.getPackageArchiveInfo(
            apkFile.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES,
        ) ?: error("This file is not a valid Android package.")

        if (archive.packageName != context.packageName) {
            error("This update belongs to a different app (${archive.packageName}).")
        }

        val archiveSigner = archive.firstSignerFingerprint()
        val installedSigner = installedSignerFingerprint()
        if (archiveSigner != null && installedSigner != null && archiveSigner != installedSigner) {
            error(
                "This update was signed with a different key than the installed app, so " +
                    "Android cannot apply it in place. Download the APK from GitHub Releases " +
                    "and install it manually (you may need to uninstall ClipVault first).",
            )
        }

        val intent = MediaIntents.installApk(context, apkFile)
        // Android 10+ background activity starts: starting from an activity
        // context is always permitted; an application context is not. Callers
        // pass the activity when they have one.
        if (host is Activity) {
            host.startActivity(intent)
        } else {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun installedSignerFingerprint(): String? = runCatching {
        context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .firstSignerFingerprint()
    }.getOrNull()

    private fun PackageInfo.firstSignerFingerprint(): String? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            this.signatures
        } ?: return null
        val first = signatures.firstOrNull() ?: return null
        return MessageDigest.getInstance("SHA-256")
            .digest(first.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun currentVersionName(): String =
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0)
                .versionName
                ?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: BuildConfig.VERSION_NAME

    fun currentVersionCode(): Long =
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        }.getOrNull() ?: BuildConfig.VERSION_CODE.toLong()

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private fun GitHubRelease.toReleaseInfo(version: String): ReleaseInfo {
        val asset = pickApkAsset(assets)
        return ReleaseInfo(
            version = version,
            tagName = tagName,
            title = name.ifBlank { "ClipVault $version" },
            notes = body,
            pageUrl = htmlUrl,
            publishedAt = publishedAt,
            apkUrl = asset?.browserDownloadUrl?.takeIf { it.startsWith("http") },
            apkName = asset?.name?.takeIf { it.isNotBlank() },
            apkSizeBytes = asset?.size ?: 0L,
            apkIsUniversal = asset?.name?.contains("universal", ignoreCase = true) == true,
        )
    }

    private fun pickApkAsset(assets: List<GitHubAsset>): GitHubAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        val abis = supportedAbis()
        val byAbi = abis.firstNotNullOfOrNull { abi ->
            apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }
        }
        return byAbi
            ?: apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apks.firstOrNull { it.name.contains("arm64", ignoreCase = true) }
            ?: apks.first()
    }

    private fun supportedAbis(): List<String> {
        val abis = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Build.SUPPORTED_ABIS.toList()
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(Build.CPU_ABI, Build.CPU_ABI2)
        }
        // Map runtime ABI names to the names used inside our artifact file names.
        return abis.mapNotNull {
            when (it) {
                "arm64-v8a" -> "arm64-v8a"
                "armeabi-v7a" -> "armeabi-v7a"
                "armeabi" -> "armeabi-v7a"
                "x86_64" -> "x86_64"
                "x86" -> "x86"
                else -> null
            }
        } + listOf("universal")
    }

    private fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return BuildConfig.VERSION_NAME
        return trimmed.removePrefix("v").removePrefix("V")
    }

    companion object {
        private const val TAG = "GitHubReleaseUpdater"
        private const val MIN_APK_BYTES = 1_000_000L // 1 MB sanity floor

        fun fromBuildConfig(context: Context): GitHubReleaseUpdater = GitHubReleaseUpdater(context)
    }
}
