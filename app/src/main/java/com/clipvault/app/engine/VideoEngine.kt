package com.clipvault.app.engine

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.DownloadRequest
import com.clipvault.app.data.model.DownloadedMedia
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.Platform
import com.clipvault.app.data.model.VideoMetadata
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.data.prefs.AppSettings
import com.clipvault.app.data.prefs.CookieStore
import com.clipvault.app.data.prefs.EngineChannel
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.concurrent.ConcurrentHashMap

/**
 * Wrapper around the bundled yt-dlp / FFmpeg / aria2c binaries.
 *
 * Everything here is 100% on-device: the native Python runtime executes yt-dlp,
 * which talks directly to the source website. There is no ClipVault backend.
 */
class VideoEngine(private val context: Context) {

    /** Emits (percent 0..100, etaSeconds, rawLine). */
    fun interface ProgressListener {
        fun onProgress(percent: Int, etaSeconds: Long, line: String)
    }

    private val engineDir: File = File(context.filesDir, "clipvault-downloads")
    private val cacheDir: File = File(context.cacheDir, "work")
    private val directResults = ConcurrentHashMap<String, DirectMediaExtractor.DirectMediaResult>()

    @Volatile
    private var initError: Throwable? = null

    @Volatile
    private var initialized = false

    val isReady: Boolean get() = initialized

    val failure: Throwable? get() = initError

    /**
     * Initialises Python, yt-dlp, FFmpeg and aria2c. Safe to call repeatedly and
     * from multiple threads; the underlying library guards itself as well.
     */
    @Synchronized
    fun ensureInitialized(): Result<Unit> {
        if (initialized) return Result.success(Unit)
        return runCatching {
            YoutubeDL.getInstance().init(context.applicationContext)
            FFmpeg.getInstance().init(context.applicationContext)
            runCatching { Aria2c.getInstance().init(context.applicationContext) }
                .onFailure { Log.w(TAG, "aria2c unavailable, falling back to native downloader", it) }
            engineDir.mkdirs()
            cacheDir.mkdirs()
            initialized = true
        }.onFailure { throwable ->
            initError = throwable
            Log.e(TAG, "Engine initialisation failed", throwable)
        }
    }

    /** Version tag of the bundled / previously downloaded yt-dlp binary. */
    fun engineVersion(): String = runCatching {
        YoutubeDL.getInstance().version(context)
    }.getOrNull() ?: "bundled"

    // -----------------------------------------------------------------------
    // Metadata
    // -----------------------------------------------------------------------

    /**
     * Fetches metadata for [url].
     *
     * Uses `--dump-single-json` so carousels / multi-video posts still return a
     * single parseable document. Primary parsing is done with org.json (always
     * present on Android) which keeps the mapping explicit and tolerant of
     * yt-dlp schema changes; the typed library model is used as a fallback.
     */
    suspend fun fetchMetadata(
        url: String,
        settings: AppSettings,
    ): Result<VideoMetadata> = withContext(Dispatchers.IO) {
        val detectedPlatform = UrlParser.platformOf(url)
        if (detectedPlatform == Platform.THREADS) {
            return@withContext runCatching {
                val direct = DirectMediaExtractor.extractThreads(url)
                directResults[url] = direct
                directResults[direct.metadata.webpageUrl] = direct
                direct.metadata
            }.recoverCatching { throwable ->
                Log.w(TAG, "Direct Threads fetchMetadata failed for $url: ${throwable.message}", throwable)
                val mapped = ErrorMapper.map(throwable, Platform.THREADS)
                throw EngineException(mapped, throwable)
            }
        }

        ensureInitialized().mapCatching {
            fun buildRequest(
                forceIpv4: Boolean,
                extractorArgs: String? = null,
            ): YoutubeDLRequest = YoutubeDLRequest(url).apply {
                addOption("--dump-single-json")
                addOption("--no-warnings")
                addOption("--no-playlist")
                addOption("--socket-timeout", "15")
                addOption("-R", "2")
                if (!extractorArgs.isNullOrBlank()) {
                    addOption("--extractor-args", extractorArgs)
                }
                addCommonOptions(settings, forceIpv4)
            }

            val initialForceIpv4 = shouldForceIpv4()
            val response = try {
                executeFetchWithFallbacks(url, detectedPlatform, settings, initialForceIpv4, ::buildRequest)
            } catch (throwable: Throwable) {
                if (!settings.hasCookies &&
                    detectedPlatform == Platform.INSTAGRAM &&
                    isAuthOrRateLimitError(throwable)
                ) {
                    DirectMediaExtractor.extractInstagramEmbedFallback(url)?.let { fallback ->
                        directResults[url] = fallback
                        directResults[fallback.metadata.webpageUrl] = fallback
                        return@mapCatching fallback.metadata
                    }
                }
                Log.w(TAG, "fetchMetadata failed for $url: ${throwable.message}", throwable)
                val mapped = ErrorMapper.map(throwable, detectedPlatform)
                throw EngineException(mapped, throwable)
            }

            val stdout = response.out.trim()
            if (stdout.isEmpty()) {
                Log.w(TAG, "fetchMetadata returned empty stdout for $url; stderr=${response.err}")
                val mapped = ErrorMapper.map(
                    YoutubeDLException(response.err.ifBlank { "The engine returned no data." }),
                    UrlParser.platformOf(url),
                )
                throw EngineException(mapped, null)
            }

            val json = runCatching { JSONObject(stdout) }.getOrElse { error ->
                val mapped = ErrorMapper.map(error, UrlParser.platformOf(url))
                throw EngineException(mapped, error)
            }

            val metadata = parseMetadata(json, url)
            if (metadata.title.isBlank() && metadata.mediaId.isNullOrBlank()) {
                throw EngineException(
                    ErrorMapper.map(
                        IllegalStateException("No video formats found"),
                        metadata.platform,
                    ),
                    null,
                )
            }
            metadata
        }
    }

    private fun parseMetadata(json: JSONObject, originalUrl: String): VideoMetadata {
        // Links that resolve to a playlist but also contain a single video
        val entry: JSONObject = run {
            val entries = json.optJSONArray("entries")
            if (json.optString("_type") == "playlist" && entries != null && entries.length() == 1) {
                entries.optJSONObject(0) ?: json
            } else {
                json
            }
        }

        val extractor = firstNonBlank(
            entry.optString("extractor_key"),
            entry.optString("extractor"),
        )

        val platform = Platform.fromExtractorKey(extractor).takeIf { it.isPrimary }
            ?: Platform.fromHost(UrlParser.hostOf(entry.optString("webpage_url").ifBlank { originalUrl }))
                .takeIf { it.isPrimary }
            ?: UrlParser.platformOf(originalUrl)

        val formats = entry.optJSONArray("formats")
        val heights = mutableListOf<Int>()
        var hasAudioOnly = false
        // Best pre-merged (single-file) format: what a "Best" download will land on
        // when yt-dlp does not need to merge separate streams.
        var bestCombinedSize = 0L
        var bestCombinedHeight = 0

        if (formats != null) {
            for (index in 0 until formats.length()) {
                val format = formats.optJSONObject(index) ?: continue
                val vcodec = format.optString("vcodec", "none")
                val acodec = format.optString("acodec", "none")
                val height = format.optInt("height", 0)
                if (vcodec != "none" && height > 0) heights += height
                if (vcodec == "none" && acodec != "none") hasAudioOnly = true
                if (vcodec != "none" && acodec != "none") {
                    val size = format.optLong("filesize", 0L)
                        .takeIf { it > 0 }
                        ?: format.optLong("filesize_approx", 0L)
                    if (size > bestCombinedSize || height > bestCombinedHeight) {
                        if (height >= bestCombinedHeight) {
                            bestCombinedHeight = height
                            if (size > 0) bestCombinedSize = size
                        }
                    }
                }
            }
        }
        if (heights.isEmpty()) {
            val single = entry.optInt("height", 0)
            if (single > 0) heights += single
        }

        val approxSize = entry.optLong("filesize_approx", 0L).takeIf { it > 0 }
            ?: entry.optLong("filesize", 0L).takeIf { it > 0 }
            ?: bestCombinedSize

        val thumbnail = entry.optString("thumbnail").ifBlank {
            entry.optJSONArray("thumbnails")?.let { thumbs ->
                if (thumbs.length() == 0) "" else thumbs.optJSONObject(thumbs.length() - 1)
                    ?.optString("url").orEmpty()
            } ?: ""
        }

        return VideoMetadata(
            url = entry.optString("webpage_url").ifBlank { originalUrl },
            platform = platform,
            title = entry.optString("title").ifBlank {
                entry.optString("fulltitle").ifBlank { "Untitled ${platform.displayName} media" }
            },
            uploader = firstNonBlank(
                entry.optString("uploader"),
                entry.optString("channel"),
                entry.optString("uploader_id"),
            ),
            durationSeconds = entry.optDouble("duration", 0.0).toInt().coerceAtLeast(0),
            thumbnailUrl = thumbnail.takeIf { it.startsWith("http") },
            webpageUrl = entry.optString("webpage_url").ifBlank { originalUrl },
            mediaId = firstNonBlank(entry.optString("id")),
            extractor = extractor,
            viewCount = entry.optLong("view_count", 0L).takeIf { it > 0 },
            uploadDate = firstNonBlank(entry.optString("upload_date")),
            availableHeights = heights.distinct().sortedDescending(),
            hasAudioOnlyFormat = hasAudioOnly,
            approxSizeBytes = approxSize,
            description = firstNonBlank(entry.optString("description"))?.take(500),
        )
    }

    // -----------------------------------------------------------------------
    // Download
    // -----------------------------------------------------------------------

    /**
     * Downloads [request] into app-private storage and returns the finished file.
     * The caller (the foreground service) is responsible for exporting it to
     * MediaStore via [MediaSaver].
     */
    suspend fun download(
        request: DownloadRequest,
        settings: AppSettings,
        processId: String,
        outputDir: File,
        listener: ProgressListener,
    ): Result<DownloadedMedia> = withContext(Dispatchers.IO) {
        runCatching {
            outputDir.mkdirs()
            val template = buildString {
                append(outputDir.absolutePath)
                append(File.separator)
                append("%(title).150B [%(id)s].%(ext)s")
            }

            val cachedDirect = directResults[request.url]
            if (request.platformEnum == Platform.THREADS || cachedDirect != null) {
                val direct = cachedDirect
                    ?: DirectMediaExtractor.extractThreads(request.url).also {
                        directResults[request.url] = it
                    }
                val directUrl = direct.urlForQuality(request.quality)
                return@runCatching downloadFromDirectUrl(
                    directUrl = directUrl,
                    request = request,
                    settings = settings,
                    processId = processId,
                    outputDir = outputDir,
                    template = template,
                    listener = listener,
                )
            }

            ensureInitialized().getOrThrow()

            fun buildDownloadRequest(
                forceIpv4: Boolean,
                extractorArgs: String? = null,
            ): YoutubeDLRequest = YoutubeDLRequest(request.url).apply {
                addOption("-o", template)
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--no-warnings")
                addOption("--socket-timeout", "20")
                addOption("--retries", "3")
                addOption("--fragment-retries", "5")
                addOption("--concurrent-fragments", "4")
                if (!extractorArgs.isNullOrBlank()) {
                    addOption("--extractor-args", extractorArgs)
                }
                addCommonOptions(settings, forceIpv4)

                when (request.kind) {
                    MediaKind.AUDIO -> {
                        addOption("-x")
                        addOption("--audio-format", request.audioFormat.extension)
                        addOption("--audio-quality", "0")
                        addAudioFormatSorter(request.audioFormat)
                    }
                    MediaKind.VIDEO -> addVideoFormatSelector(request.quality)
                }

                if (settings.preferAria2) {
                    // yt-dlp calls the bundled aria2c through its .so name.
                    addOption("--downloader", "libaria2c.so")
                    addOption("--downloader-args", "aria2c:--max-connection-per-server=8")
                }
                if (settings.rateLimitKbps > 0) {
                    addOption("-r", "${settings.rateLimitKbps}K")
                }
            }

            val progressCallback: (Float, Long, String?) -> Unit = { progress, eta, line ->
                val percent = when {
                    progress.isNaN() || progress < 0f -> 0
                    progress > 100f -> 100
                    else -> progress.toInt()
                }
                listener.onProgress(percent, eta, line ?: "")
            }

            val initialForceIpv4 = shouldForceIpv4()
            try {
                executeDownloadWithFallbacks(
                    request = request,
                    settings = settings,
                    processId = processId,
                    initialForceIpv4 = initialForceIpv4,
                    buildRequest = ::buildDownloadRequest,
                    progressCallback = progressCallback,
                )
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                if (!settings.hasCookies &&
                    request.platformEnum == Platform.INSTAGRAM &&
                    isAuthOrRateLimitError(throwable)
                ) {
                    val fallback = DirectMediaExtractor.extractInstagramEmbedFallback(request.url)
                    if (fallback != null) {
                        directResults[request.url] = fallback
                        return@runCatching downloadFromDirectUrl(
                            directUrl = fallback.urlForQuality(request.quality),
                            request = request,
                            settings = settings,
                            processId = processId,
                            outputDir = outputDir,
                            template = template,
                            listener = listener,
                        )
                    }
                }
                Log.w(TAG, "download failed for ${request.url}: ${throwable.message}", throwable)
                val mapped = ErrorMapper.map(throwable, request.platformEnum)
                throw EngineException(mapped, throwable)
            }

            val produced = newestFileIn(outputDir)
                ?: throw EngineException(
                    ErrorMapper.map(
                        IllegalStateException("The engine finished but produced no file."),
                        request.platformEnum,
                    ),
                    null,
                )

            DownloadedMedia(
                file = produced,
                kind = request.kind,
                mimeType = mimeTypeFor(request, produced),
                extension = produced.extension.lowercase().ifBlank {
                    if (request.kind == MediaKind.AUDIO) request.audioFormat.extension else "mp4"
                },
            )
        }
    }

    private suspend fun downloadFromDirectUrl(
        directUrl: String,
        request: DownloadRequest,
        settings: AppSettings,
        processId: String,
        outputDir: File,
        template: String,
        listener: ProgressListener,
    ): DownloadedMedia {
        if (request.kind == MediaKind.VIDEO) {
            val safeTitle = request.title
                .replace(Regex("""[\\/:*?"<>|\r\n]+"""), " ")
                .trim()
                .take(80)
                .ifBlank { request.platformEnum.displayName }
            val idSuffix = request.mediaId?.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
            val targetFile = File(outputDir, "$safeTitle$idSuffix.mp4")
            try {
                DirectMediaExtractor.downloadDirect(
                    videoUrl = directUrl,
                    outputFile = targetFile,
                    listener = listener,
                    rateLimitKbps = settings.rateLimitKbps,
                )
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                throw EngineException(ErrorMapper.map(throwable, request.platformEnum), throwable)
            }
            return DownloadedMedia(
                file = targetFile,
                kind = MediaKind.VIDEO,
                mimeType = "video/mp4",
                extension = "mp4",
            )
        }

        ensureInitialized().getOrThrow()
        val audioRequest = YoutubeDLRequest(directUrl).apply {
            addOption("-o", template)
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("-x")
            addOption("--audio-format", request.audioFormat.extension)
            addOption("--audio-quality", "0")
            addAudioFormatSorter(request.audioFormat)
            addCommonOptions(settings, shouldForceIpv4())
            if (settings.rateLimitKbps > 0) {
                addOption("-r", "${settings.rateLimitKbps}K")
            }
        }
        try {
            YoutubeDL.getInstance().execute(audioRequest, processId) { progress, eta, line ->
                val percent = when {
                    progress.isNaN() || progress < 0f -> 0
                    progress > 100f -> 100
                    else -> progress.toInt()
                }
                listener.onProgress(percent, eta, line ?: "")
            }
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            throw EngineException(ErrorMapper.map(throwable, request.platformEnum), throwable)
        }
        val produced = newestFileIn(outputDir)
            ?: throw EngineException(
                ErrorMapper.map(IllegalStateException("The engine finished but produced no file."), request.platformEnum),
                null,
            )
        return DownloadedMedia(
            file = produced,
            kind = MediaKind.AUDIO,
            mimeType = mimeTypeFor(request, produced),
            extension = produced.extension.lowercase().ifBlank { request.audioFormat.extension },
        )
    }

    private fun executeFetchWithFallbacks(
        url: String,
        platform: Platform,
        settings: AppSettings,
        initialForceIpv4: Boolean,
        buildRequest: (Boolean, String?) -> YoutubeDLRequest,
    ): com.yausername.youtubedl_android.YoutubeDLResponse {
        var useIpv4 = initialForceIpv4
        return try {
            YoutubeDL.getInstance().execute(buildRequest(useIpv4, null))
        } catch (firstError: Throwable) {
            var lastError = firstError
            if (!useIpv4 && isIpv6UnreachableError(firstError)) {
                Log.w(TAG, "fetchMetadata hit IPv6 reachability error for $url; retrying with --force-ipv4")
                useIpv4 = true
                try {
                    return YoutubeDL.getInstance().execute(buildRequest(true, null))
                } catch (ipv4Error: Throwable) {
                    lastError = ipv4Error
                }
            }
            val fallbackArgs = if (!settings.hasCookies && isAuthOrRateLimitError(lastError)) {
                loginFreeExtractorArgs(platform)
            } else {
                null
            }
            if (fallbackArgs != null) {
                Log.w(TAG, "fetchMetadata hit auth/bot wall for $url; retrying login-free args=$fallbackArgs")
                return YoutubeDL.getInstance().execute(buildRequest(useIpv4, fallbackArgs))
            }
            throw lastError
        }
    }

    private fun executeDownloadWithFallbacks(
        request: DownloadRequest,
        settings: AppSettings,
        processId: String,
        initialForceIpv4: Boolean,
        buildRequest: (Boolean, String?) -> YoutubeDLRequest,
        progressCallback: (Float, Long, String?) -> Unit,
    ) {
        var useIpv4 = initialForceIpv4
        try {
            YoutubeDL.getInstance().execute(
                request = buildRequest(useIpv4, null),
                processId = processId,
                callback = progressCallback,
            )
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (firstError: Throwable) {
            var lastError = firstError
            if (!useIpv4 && isIpv6UnreachableError(firstError)) {
                Log.w(TAG, "download hit IPv6 reachability error for ${request.url}; retrying with --force-ipv4")
                useIpv4 = true
                try {
                    YoutubeDL.getInstance().execute(
                        request = buildRequest(true, null),
                        processId = processId,
                        callback = progressCallback,
                    )
                    return
                } catch (cancellation: kotlinx.coroutines.CancellationException) {
                    throw cancellation
                } catch (ipv4Error: Throwable) {
                    lastError = ipv4Error
                }
            }
            val fallbackArgs = if (!settings.hasCookies && isAuthOrRateLimitError(lastError)) {
                loginFreeExtractorArgs(request.platformEnum)
            } else {
                null
            }
            if (fallbackArgs != null) {
                Log.w(TAG, "download hit auth/bot wall for ${request.url}; retrying login-free args=$fallbackArgs")
                YoutubeDL.getInstance().execute(
                    request = buildRequest(useIpv4, fallbackArgs),
                    processId = processId,
                    callback = progressCallback,
                )
                return
            }
            throw lastError
        }
    }

    private fun loginFreeExtractorArgs(platform: Platform): String? = when (platform) {
        Platform.YOUTUBE -> "youtube:player_client=android_vr,ios,web"
        Platform.TIKTOK -> "tiktok:api_hostname=api22-normal-c-useast2a.tiktokv.com"
        else -> null
    }

    private fun isAuthOrRateLimitError(throwable: Throwable): Boolean {
        val text = (throwable.message ?: throwable.cause?.message ?: "").lowercase()
        return text.contains("login required") ||
            text.contains("sign in") ||
            text.contains("cookies") ||
            text.contains("captcha") ||
            text.contains("bot") ||
            text.contains("http error 401") ||
            text.contains("http error 403") ||
            text.contains("http error 429") ||
            text.contains("requested content is not available")
    }

    fun cancel(processId: String): Boolean =
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }.getOrDefault(false)

    /** Deletes partial artifacts left behind by a cancelled / failed download. */
    fun cleanWorkDir(dir: File = cacheDir) {
        runCatching { dir.deleteRecursively() }
        runCatching { dir.mkdirs() }
    }

    // -----------------------------------------------------------------------
    // Engine updates
    // -----------------------------------------------------------------------

    /** Downloads the newest yt-dlp binary for the configured channel. */
    suspend fun updateEngine(channel: EngineChannel): Result<YoutubeDL.UpdateStatus> =
        withContext(Dispatchers.IO) {
            ensureInitialized().mapCatching {
                val updateChannel = when (channel) {
                    EngineChannel.STABLE -> YoutubeDL.UpdateChannel.STABLE
                    EngineChannel.NIGHTLY -> YoutubeDL.UpdateChannel.NIGHTLY
                    EngineChannel.MASTER -> YoutubeDL.UpdateChannel.MASTER
                }
                YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, updateChannel)
                    ?: YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE
            }
        }

    // -----------------------------------------------------------------------
    // Format selection
    // -----------------------------------------------------------------------

    private fun YoutubeDLRequest.addCommonOptions(
        settings: AppSettings,
        forceIpv4: Boolean,
    ) {
        if (forceIpv4) {
            addOption("--force-ipv4")
        }
        if (settings.hasCookies) {
            CookieStore.cookiesPath(context)?.let { path -> addOption("--cookies", path) }
        }
        // Note: no --no-check-certificates / custom --user-agent here on purpose.
        // Those flags are the #1 cause of silent breakage on YouTube and TikTok.
    }

    /**
     * Returns true when the active Android network has IPv4 connectivity but no
     * global IPv6 default route.
     *
     * On such networks (common on Wi-Fi routers with only link-local `fe80::`),
     * Python's `urllib`/`requests` inside yt-dlp can still resolve AAAA records
     * for dual-stack sites like Instagram and fail with
     * `[Errno 101] Network is unreachable`.
     */
    private fun shouldForceIpv4(): Boolean = runCatching {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val lp = manager.getLinkProperties(network) ?: return false

        val hasIpv4 = lp.linkAddresses.any { linkAddr ->
            val addr = linkAddr.address
            addr is Inet4Address && !addr.isLoopbackAddress
        }
        if (!hasIpv4) return false

        val hasGlobalIpv6Address = lp.linkAddresses.any { linkAddr ->
            val addr = linkAddr.address
            addr is Inet6Address &&
                !addr.isLoopbackAddress &&
                !addr.isLinkLocalAddress &&
                !addr.isSiteLocalAddress &&
                !addr.isAnyLocalAddress
        }
        val hasIpv6DefaultRoute = lp.routes.any { route ->
            route.isDefaultRoute && route.destination.address is Inet6Address
        }

        !(hasGlobalIpv6Address && hasIpv6DefaultRoute)
    }.getOrDefault(false)

    private fun isIpv6UnreachableError(throwable: Throwable): Boolean {
        val text = (throwable.message ?: throwable.cause?.message ?: "").lowercase()
        return text.contains("errno 101") ||
            text.contains("network is unreachable") ||
            text.contains("errno 99") ||
            text.contains("cannot assign requested address") ||
            text.contains("errno 113") ||
            text.contains("no route to host") ||
            text.contains("address family not supported")
    }

    private fun YoutubeDLRequest.addVideoFormatSelector(quality: VideoQuality) {
        val heightCap = quality.maxHeight
        val merge = "+bestaudio/best"
        val selector = if (heightCap == null) {
            // Prefer a ready-made mp4, otherwise merge the best video with the best audio.
            "bv*[ext=mp4][vcodec^=avc1]+ba[ext=m4a]/bv*[ext=mp4]+ba/b[ext=mp4]/b$merge"
        } else {
            "bv*[height<=$heightCap][ext=mp4][vcodec^=avc1]+ba[ext=m4a]/" +
                "bv*[height<=$heightCap]+ba/b[height<=$heightCap]/b$merge"
        }
        addOption("-f", selector)
        addOption("--merge-output-format", "mp4")
        addOption("--remux-video", "mp4")
    }

    private fun YoutubeDLRequest.addAudioFormatSorter(format: AudioFormat) {
        when (format) {
            AudioFormat.M4A -> addOption("-S", "ext:m4a,acodec:aac,abr")
            AudioFormat.MP3 -> addOption("-S", "acodec:mp3,abr")
            AudioFormat.OPUS -> addOption("-S", "acodec:opus,abr")
            AudioFormat.FLAC -> addOption("-S", "acodec:flac")
            AudioFormat.WAV -> addOption("-S", "acodec:pcm_s16le")
        }
    }

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()

    private fun newestFileIn(dir: File): File? =
        dir.listFiles()
            ?.filter { it.isFile && it.length() > 0 && it.extension.lowercase() !in NON_MEDIA_EXTENSIONS }
            ?.maxByOrNull { it.lastModified() }

    private fun mimeTypeFor(request: DownloadRequest, file: File): String = when (request.kind) {
        MediaKind.AUDIO -> mimeTypeForExtension(file.extension.lowercase(), request.audioFormat)
        MediaKind.VIDEO -> when (file.extension.lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "3gp" -> "video/3gpp"
            else -> "video/mp4"
        }
    }

    private fun mimeTypeForExtension(extension: String, fallback: AudioFormat): String = when (extension) {
        "m4a", "mp4" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "aac" -> "audio/aac"
        else -> fallback.mimeType
    }

    /** Wraps a failure that already carries a user-facing explanation. */
    class EngineException(
        val userFacing: ErrorMapper.UserFacingError,
        cause: Throwable?,
    ) : Exception(userFacing.headline, cause)

    companion object {
        private const val TAG = "VideoEngine"

        private val NON_MEDIA_EXTENSIONS = setOf(
            "part", "ytdl", "tmp", "temp", "json", "description", "vtt", "srt", "ass", "lrc",
            "jpg", "jpeg", "png", "webp", "txt",
        )

        @Volatile
        private var instance: VideoEngine? = null

        fun get(context: Context): VideoEngine =
            instance ?: synchronized(this) {
                instance ?: VideoEngine(context.applicationContext).also { instance = it }
            }
    }
}
