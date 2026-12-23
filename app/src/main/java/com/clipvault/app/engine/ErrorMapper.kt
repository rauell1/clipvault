package com.clipvault.app.engine

import com.clipvault.app.data.model.Platform
import com.yausername.youtubedl_android.YoutubeDL

/**
 * yt-dlp reports failures as raw stderr. This turns the most common ones into
 * something a user can act on, and keeps the original text as a secondary line.
 */
object ErrorMapper {

    data class UserFacingError(
        val headline: String,
        val guidance: String,
        val technical: String? = null,
        val canRetry: Boolean = true,
        val needsCookies: Boolean = false,
        val needsEngineUpdate: Boolean = false,
    ) {
        val fullMessage: String
            get() = listOfNotNull(headline, guidance.takeIf { it.isNotBlank() }).joinToString("\n\n")
    }

    fun map(throwable: Throwable, platform: Platform? = null, httpsRequired: Boolean = false): UserFacingError {
        if (throwable is YoutubeDL.CanceledException) {
            return UserFacingError(
                headline = "Download cancelled",
                guidance = "Nothing was written to your gallery.",
                canRetry = true,
            )
        }

        val raw = (throwable.message ?: throwable.cause?.message ?: throwable.toString()).trim()
        val lower = raw.lowercase()

        // --- Authentication / region walls ---------------------------------
        if (lower.contains("login required") || lower.contains("requested content is not available") ||
            lower.contains("private") || lower.contains("you need to log in") ||
            lower.contains("cookies") || lower.contains("age-restricted") ||
            lower.contains("confirm your age") || lower.contains("members-only") ||
            lower.contains("only available to") || lower.contains("login") ||
            lower.contains("sign in") || lower.contains("http error 401") ||
            lower.contains("unauthorized")
        ) {
            return UserFacingError(
                headline = "This post needs a logged-in session",
                guidance = logInGuidance(platform),
                technical = raw,
                needsCookies = true,
            )
        }

        if (lower.contains("unsupported url") || lower.contains("no video formats found") ||
            lower.contains("no video could be found") || lower.contains("no media found")
        ) {
            return UserFacingError(
                headline = "No downloadable media on that page",
                guidance = "The link opened, but the platform did not expose a video or audio stream. " +
                    "Check that you shared a single post, reel, short or video rather than a profile.",
                technical = raw,
                canRetry = false,
            )
        }

        // --- Specific HTTP status errors (must run before generic "unable to download webpage") ---
        if (lower.contains("http error 429") || lower.contains("too many requests")) {
            return UserFacingError(
                headline = "The platform is rate limiting your IP",
                guidance = "Wait a few minutes before downloading from this platform again. " +
                    "Adding cookies from a logged-in browser session usually lifts the limit.",
                technical = raw,
                needsCookies = true,
            )
        }

        if (lower.contains("http error 403") || lower.contains("forbidden")) {
            return UserFacingError(
                headline = "The platform refused the request",
                guidance = "Update the media engine in Settings, then retry. If it keeps failing, " +
                    "import cookies from a browser where you are logged in to ${platform?.displayName ?: "the site"}.",
                technical = raw,
                needsCookies = true,
                needsEngineUpdate = true,
            )
        }

        if (lower.contains("http error 404") || lower.contains("not found")) {
            return UserFacingError(
                headline = "That post no longer exists",
                guidance = "It may have been deleted or made private.",
                technical = raw,
                canRetry = false,
            )
        }

        // --- Network -------------------------------------------------------
        if (lower.contains("unable to download webpage") || lower.contains("getaddrinfo") ||
            lower.contains("timed out") || lower.contains("connection reset") ||
            lower.contains("network is unreachable") || lower.contains("ssl") ||
            lower.contains("certificate") || lower.contains("temporary failure in name resolution")
        ) {
            return UserFacingError(
                headline = "Could not reach the source",
                guidance = "Check your connection, disable any VPN, and try again. " +
                    "Some networks block short-link redirects used by X, TikTok and Instagram.",
                technical = raw,
            )
        }

        // --- Engine / packaging issues -------------------------------------
        if (lower.contains("ffmpeg") && (lower.contains("not found") || lower.contains("not installed"))) {
            return UserFacingError(
                headline = "FFmpeg could not start",
                guidance = "Close ClipVault completely and open it again so the bundled FFmpeg " +
                    "binary can be unpacked, then retry.",
                technical = raw,
                needsEngineUpdate = true,
            )
        }

        if (lower.contains("no space left") || lower.contains("enospc")) {
            return UserFacingError(
                headline = "Your storage is full",
                guidance = "Free up some space, or pick a lower quality, then retry.",
                technical = raw,
            )
        }

        if (lower.contains("interrupted") || lower.contains("cancelled") || lower.contains("canceled")) {
            return UserFacingError(
                headline = "Download cancelled",
                guidance = "Nothing was added to your gallery.",
                technical = raw,
            )
        }

        if (lower.contains("unsupported url") || httpsRequired) {
            return UserFacingError(
                headline = "Unsupported link",
                guidance = "ClipVault supports X, Instagram, Threads, TikTok, LinkedIn, YouTube and other public video links.",
                technical = raw,
                canRetry = false,
            )
        }

        // --- Fallback -------------------------------------------------------
        val summary = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("[") }
            .lastOrNull { it.contains("ERROR", ignoreCase = true) }
            ?: raw.lineSequence().lastOrNull { it.isNotBlank() }?.trim()

        return UserFacingError(
            headline = "Download failed",
            guidance = summary?.take(240)
                ?: "The media engine returned an unexpected error. Try again, or update the engine in Settings.",
            technical = raw.takeLast(4_000).takeIf { it.isNotBlank() },
        )
    }

    fun shortMessage(throwable: Throwable, platform: Platform? = null): String = map(throwable, platform).headline

    /** Prebuilt error for Settings -> "Wi-Fi only". */
    fun wifiRequired(): UserFacingError = UserFacingError(
        headline = "Wi-Fi only is on",
        guidance = "ClipVault will not start a download on mobile data. Connect to Wi-Fi, or turn off " +
            "\"Wi-Fi only\" in Settings, then retry.",
        canRetry = true,
    )

    /** Prebuilt error for a download started while another is running. */
    fun alreadyRunning(): UserFacingError = UserFacingError(
        headline = "Another download is running",
        guidance = "Wait for the current download to finish, or cancel it from the notification.",
        canRetry = true,
    )

    private fun logInGuidance(platform: Platform?): String = when (platform) {
        Platform.X ->
            "X requires a logged-in session for many posts. Log in to x.com in your browser, export " +
                "cookies.txt (Netscape format) with a cookie extension, then paste it under Settings → Cookie import."
        Platform.INSTAGRAM ->
            "Instagram only serves most media to logged-in users. Export cookies.txt from a browser where " +
                "you are signed in and paste it under Settings → Cookie import."
        Platform.THREADS ->
            "This Threads post may be private or restricted. Public Threads videos download without signing in."
        Platform.TIKTOK ->
            "TikTok may be asking for a captcha. Try again in a minute, or import cookies from a browser " +
                "where you are signed in (Settings → Cookie import)."
        Platform.LINKEDIN ->
            "LinkedIn restricts videos to signed-in viewers. Export cookies.txt from a logged-in browser " +
                "session and import it from Settings."
        Platform.YOUTUBE ->
            "YouTube is asking to confirm you are not a bot. Import cookies from a signed-in browser " +
                "session from Settings → Cookie import, or wait a few minutes and retry."
        else ->
            "This page needs a signed-in session. Export cookies.txt from your browser and import it " +
                "from Settings → Cookie import."
    }
}
