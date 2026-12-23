package com.clipvault.app.engine

import com.clipvault.app.data.model.Platform
import com.clipvault.app.data.model.VideoMetadata
import com.clipvault.app.data.model.VideoQuality
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Login-free direct HTML/JSON media extractor for platforms whose public pages
 * embed playable video streams directly (e.g. Threads, and Instagram embed
 * fallback when yt-dlp hits a login wall).
 */
object DirectMediaExtractor {

    data class VideoVariant(
        val url: String,
        val height: Int,
        val width: Int,
    )

    data class DirectMediaResult(
        val metadata: VideoMetadata,
        val videoUrl: String,
        val variants: List<VideoVariant> = emptyList(),
    ) {
        fun urlForQuality(quality: VideoQuality): String {
            val maxHeight = quality.maxHeight ?: return videoUrl
            if (variants.isEmpty()) return videoUrl
            val matching = variants.filter { it.height in 1..maxHeight }
            return (matching.maxByOrNull { it.height }
                ?: variants.minByOrNull { if (it.height > 0) it.height else Int.MAX_VALUE })
                ?.url
                ?: videoUrl
        }
    }

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val threadsCodeRegex = Regex("""/(?:post|t)/([A-Za-z0-9_-]+)""")
    private val threadsUserRegex = Regex("""/@([^/?#]+)""")
    private val instagramCodeRegex = Regex("""/(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)""")
    private val videoVersionsRegex = Regex(""""video_versions"\s*:\s*(\[[^\]]+\])""")
    private val origHeightRegex = Regex(""""original_height"\s*:\s*(\d+)""")
    private val origWidthRegex = Regex(""""original_width"\s*:\s*(\d+)""")
    private val igVideoUrlRegex = Regex(""""video_url"\s*:\s*"(https://[^"]+)"""")

    /**
     * Fetches a public Threads post or `/share/...` link without login/cookies
     * and extracts the embedded MP4 `video_versions` and OpenGraph metadata.
     */
    fun extractThreads(url: String): DirectMediaResult {
        val (finalUrl, html) = fetchHtml(url)
        val unescaped = html
            .replace("\\/", "/")
            .replace("\\u0026", "&")

        val shortcode = threadsCodeRegex.find(finalUrl)?.groupValues?.getOrNull(1)
        val cleanWebpageUrl = finalUrl.substringBefore('?')

        val variants = extractThreadsVideoVariants(unescaped, shortcode)
        val best = variants.maxByOrNull { it.height } ?: variants.firstOrNull()
            ?: throw IllegalStateException("No video formats found")

        val ogTitle = extractMetaTag(html, "og:title")?.let(::decodeHtmlEntities)
        val ogDesc = extractMetaTag(html, "og:description")?.let(::decodeHtmlEntities)
        val ogImage = extractMetaTag(html, "og:image")?.let(::decodeHtmlEntities)

        val uploader = threadsUserRegex.find(finalUrl)?.groupValues?.getOrNull(1)
            ?.let { "@$it" }
            ?: ogTitle?.substringBefore(" on Threads")?.trim()?.takeIf { it.isNotBlank() }

        val title = ogDesc?.takeIf { it.isNotBlank() }
            ?: ogTitle?.takeIf { it.isNotBlank() }
            ?: "Threads video"

        val heights = variants.map { it.height }.filter { it > 0 }.distinct().sortedDescending()
        val metadata = VideoMetadata(
            url = cleanWebpageUrl,
            platform = Platform.THREADS,
            title = title,
            uploader = uploader,
            durationSeconds = 0,
            thumbnailUrl = ogImage?.takeIf { it.startsWith("http") },
            webpageUrl = cleanWebpageUrl,
            mediaId = shortcode,
            extractor = "threads-direct",
            availableHeights = heights,
            hasAudioOnlyFormat = false,
            approxSizeBytes = 0L,
            description = ogDesc?.take(500),
        )
        return DirectMediaResult(metadata = metadata, videoUrl = best.url, variants = variants)
    }

    /**
     * Login-free fallback for public Instagram posts/reels when yt-dlp fails
     * with a login or rate-limit error and no cookies are configured.
     */
    fun extractInstagramEmbedFallback(url: String): DirectMediaResult? = runCatching {
        val match = instagramCodeRegex.find(url) ?: return null
        val shortcode = match.groupValues[1]
        val isReel = url.contains("/reel", ignoreCase = true)
        val embedUrl = if (isReel) {
            "https://www.instagram.com/reel/$shortcode/embed/captioned/"
        } else {
            "https://www.instagram.com/p/$shortcode/embed/captioned/"
        }

        val (_, html) = fetchHtml(embedUrl)
        val unescaped = html
            .replace("\\/", "/")
            .replace("\\u0026", "&")

        val videoUrl = igVideoUrlRegex.find(unescaped)?.groupValues?.getOrNull(1)
            ?: extractVideoVersionsFromWindow(unescaped).firstOrNull()?.url
            ?: return null

        val ogTitle = extractMetaTag(html, "og:title")?.let(::decodeHtmlEntities)
        val ogDesc = extractMetaTag(html, "og:description")?.let(::decodeHtmlEntities)
        val ogImage = extractMetaTag(html, "og:image")?.let(::decodeHtmlEntities)

        val cleanUrl = "https://www.instagram.com/${if (isReel) "reel" else "p"}/$shortcode/"
        val metadata = VideoMetadata(
            url = cleanUrl,
            platform = Platform.INSTAGRAM,
            title = ogDesc?.takeIf { it.isNotBlank() }
                ?: ogTitle?.takeIf { it.isNotBlank() }
                ?: "Instagram video",
            uploader = null,
            durationSeconds = 0,
            thumbnailUrl = ogImage?.takeIf { it.startsWith("http") },
            webpageUrl = cleanUrl,
            mediaId = shortcode,
            extractor = "instagram-embed",
            availableHeights = emptyList(),
            hasAudioOnlyFormat = false,
            approxSizeBytes = 0L,
            description = ogDesc?.take(500),
        )
        DirectMediaResult(metadata = metadata, videoUrl = videoUrl)
    }.getOrNull()

    /**
     * Streams [videoUrl] directly into [outputFile], emitting 0..100 progress
     * updates and supporting coroutine cancellation.
     */
    suspend fun downloadDirect(
        videoUrl: String,
        outputFile: File,
        listener: VideoEngine.ProgressListener,
        rateLimitKbps: Int = 0,
    ): File {
        val request = Request.Builder()
            .url(videoUrl)
            .header("User-Agent", USER_AGENT)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP error ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastPercent = -1
            val startNanos = System.nanoTime()
            val bytesPerSecondLimit = if (rateLimitKbps > 0) rateLimitKbps.toLong() * 1024L else 0L

            outputFile.parentFile?.mkdirs()
            body.byteStream().use { input ->
                outputFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (bytesPerSecondLimit > 0L) {
                            val expectedMs = (downloaded * 1000L) / bytesPerSecondLimit
                            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
                            val delayMs = expectedMs - elapsedMs
                            if (delayMs > 0L) delay(delayMs)
                        }
                        if (totalBytes > 0) {
                            val percent = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                listener.onProgress(percent, -1L, "")
                            }
                        }
                    }
                    output.flush()
                }
            }
        }
        listener.onProgress(100, 0L, "")
        return outputFile
    }

    private fun fetchHtml(url: String): Pair<String, String> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Sec-Fetch-Mode", "navigate")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP error ${response.code}")
            }
            val finalUrl = response.request.url.toString()
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) {
                throw IOException("Unable to download webpage: empty response")
            }
            return finalUrl to body
        }
    }

    private fun extractThreadsVideoVariants(unescaped: String, shortcode: String?): List<VideoVariant> {
        if (!shortcode.isNullOrBlank()) {
            val marker = "\"code\":\"$shortcode\""
            val codeIndex = unescaped.indexOf(marker)
            if (codeIndex >= 0) {
                val windowEnd = (codeIndex + 30_000).coerceAtMost(unescaped.length)
                val window = unescaped.substring(codeIndex, windowEnd)
                val scoped = extractVideoVersionsFromWindow(window)
                if (scoped.isNotEmpty()) return scoped
            }
        }
        return extractVideoVersionsFromWindow(unescaped)
    }

    private fun extractVideoVersionsFromWindow(window: String): List<VideoVariant> {
        val match = videoVersionsRegex.find(window) ?: return emptyList()
        val array = runCatching { JSONArray(match.groupValues[1]) }.getOrNull() ?: return emptyList()
        val fallbackHeight = origHeightRegex.find(window)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val fallbackWidth = origWidthRegex.find(window)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val results = mutableListOf<VideoVariant>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (!url.startsWith("http")) continue
            val height = obj.optInt("height", 0).takeIf { it > 0 } ?: fallbackHeight
            val width = obj.optInt("width", 0).takeIf { it > 0 } ?: fallbackWidth
            results += VideoVariant(url = url, height = height, width = width)
        }
        return results
    }

    private fun extractMetaTag(html: String, property: String): String? {
        val escaped = Regex.escape(property)
        val p1 = Regex("""property=["']$escaped["'][^>]*content=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        val p2 = Regex("""content=["']([^"']*)["'][^>]*property=["']$escaped["']""", RegexOption.IGNORE_CASE)
        return p1.find(html)?.groupValues?.getOrNull(1)
            ?: p2.find(html)?.groupValues?.getOrNull(1)
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&#064;", "@")
        .replace("&#64;", "@")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()
}
