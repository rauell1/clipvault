package com.clipvault.app.engine

import android.net.Uri
import com.clipvault.app.BuildConfig
import com.clipvault.app.data.model.Platform

/**
 * Turns the noisy text users actually share
 * ("Look at this 😂 https://x.com/foo/status/123?s=20 more text") into one clean,
 * canonical URL, and classifies which platform it belongs to.
 *
 * Only [Uri] is used from the Android framework, so the parsing rules live in a
 * single, unit-testable place.
 */
object UrlParser {

    private val httpUrlRegex = Regex(
        pattern = """https?://[^\s<>"'“”‘’]+""",
        option = RegexOption.IGNORE_CASE,
    )

    private val bareDomainRegex = Regex(
        pattern = """(?<![\w@./-])((?:www\.)?(?:x\.com|twitter\.com|instagram\.com|instagr\.am|tiktok\.com|linkedin\.com|lnkd\.in|youtu\.be|youtube\.com|music\.youtube\.com|youtube-nocookie\.com)/[^\s<>"'“”‘’]*)""",
        option = RegexOption.IGNORE_CASE,
    )

    /** Query params that carry real meaning and must survive normalisation. */
    private val youtubeKeepParams = setOf("v", "list", "index", "start")

    data class Parsed(
        val url: String,
        val platform: Platform,
        val wasSharedText: Boolean,
    )

    /**
     * Extracts the first usable URL from arbitrary shared text.
     * Returns null when the text contains no link ClipVault can use.
     */
    fun extract(text: String?): Parsed? {
        val input = text?.trim().orEmpty()
        if (input.isEmpty()) return null

        val fromHttp = httpUrlRegex.findAll(input)
            .map { it.value }
            .firstOrNull { !isIgnoredHost(hostOf(it)) }
        if (fromHttp != null) {
            return Parsed(
                url = normalize(fromHttp) ?: fromHttp,
                platform = Platform.fromHost(hostOf(fromHttp)),
                wasSharedText = fromHttp.length < input.length,
            )
        }

        val bare = bareDomainRegex.find(input)?.value ?: return null
        val withScheme = "https://" + bare.removePrefix("https://").removePrefix("http://")
        return Parsed(
            url = normalize(withScheme) ?: withScheme,
            platform = Platform.fromHost(hostOf(withScheme)),
            wasSharedText = true,
        )
    }

    /**
     * "store" builds distributed through Google Play must not offer YouTube
     * extraction (Play policy forbids it), so the engine is compile-time gated by
     * BuildConfig.ENABLE_YOUTUBE. GitHub builds keep full support.
     */
    fun isYouTubeBlocked(platform: Platform): Boolean =
        platform == Platform.YOUTUBE && !BuildConfig.ENABLE_YOUTUBE

    /** Convenience for the ViewModel: parsed URL or null. */
    fun cleanUrl(text: String?): String? = extract(text)?.url

    fun platformOf(url: String?): Platform = Platform.fromHost(hostOf(url))

    fun isSupported(text: String?): Boolean {
        val parsed = extract(text) ?: return false
        return parsed.platform.isPrimary && !isYouTubeBlocked(parsed.platform)
    }

    /**
     * Canonicalises a link: https scheme, brand host, no tracking parameters.
     *
     * X/IG/TikTok/LinkedIn identify a post through the path, so *all* query
     * parameters are dropped. YouTube keeps only `v`, `list`, `index`, `start`.
     */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.', ',', ')', ']', '}', ';', ':', '!', '?', '\'', '"')
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> "https://$trimmed"
        }
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val platform = Platform.fromHost(host)

        val builder = Uri.Builder()
            .scheme("https")
            .authority(canonicalHost(host, platform))

        val segments = uri.pathSegments.filter { it.isNotBlank() }
        segments.forEach { builder.appendPath(it) }

        if (platform == Platform.YOUTUBE) {
            uri.queryParameterNames.forEach { key ->
                if (key in youtubeKeepParams) {
                    uri.getQueryParameters(key).forEach { value ->
                        if (value.isNotBlank()) builder.appendQueryParameter(key, value)
                    }
                }
            }
        }

        if (segments.isEmpty() && uri.queryParameterNames.isEmpty()) {
            return "https://${canonicalHost(host, platform)}"
        }
        return builder.build().toString().ifBlank { null }
    }

    private fun isIgnoredHost(host: String?): Boolean {
        val value = host?.lowercase() ?: return true
        return value.isEmpty() ||
            value.endsWith("play.google.com") ||
            value.endsWith("facebook.com") ||
            value.endsWith("threads.net") ||
            value.endsWith("google.com")
    }

    private fun canonicalHost(host: String, platform: Platform): String {
        val lowered = host.lowercase()
        return when (platform) {
            Platform.X -> "x.com"
            Platform.INSTAGRAM ->
                if (lowered.endsWith("instagr.am")) "instagr.am" else "www.instagram.com"
            Platform.TIKTOK ->
                if (lowered.startsWith("vm.") || lowered.startsWith("vt.")) lowered else "www.tiktok.com"
            Platform.LINKEDIN ->
                if (lowered.endsWith("lnkd.in")) "lnkd.in" else "www.linkedin.com"
            Platform.YOUTUBE -> lowered.removePrefix("www.")
            Platform.OTHER -> lowered
        }
    }

    fun hostOf(url: String?): String? {
        val value = url?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching {
            val withScheme = if (value.startsWith("http", true)) value else "https://$value"
            Uri.parse(withScheme).host?.lowercase()
        }.getOrNull()
    }

    /**
     * Heuristic for links that are almost certainly not a single post
     * (home pages, profiles, channel roots). Used only to show a nicer hint;
     * the engine still gets the final say.
     */
    fun isProbablyNotMedia(url: String?): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return true
        val platform = Platform.fromHost(uri.host)
        val segments = uri.pathSegments.filter { it.isNotBlank() }

        return when (platform) {
            Platform.X -> segments.getOrNull(1) != "status" && segments.getOrNull(1) != "i"
            Platform.INSTAGRAM -> {
                val head = segments.dropWhile { it == "share" }.firstOrNull()
                head !in setOf("p", "reel", "reels", "tv")
            }
            Platform.TIKTOK -> segments.none { it.startsWith("video") } &&
                segments.none { it.startsWith("photo") } &&
                !uri.host.orEmpty().startsWith("vm.")
            Platform.LINKEDIN -> segments.none {
                it.contains("urn:li") || it.startsWith("posts") || it.contains("activity")
            }
            Platform.YOUTUBE -> segments.firstOrNull() == "watch" &&
                uri.getQueryParameter("v").isNullOrBlank()
            else -> segments.isEmpty()
        }
    }
}
