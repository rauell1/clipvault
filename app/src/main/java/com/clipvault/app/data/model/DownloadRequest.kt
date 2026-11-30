package com.clipvault.app.data.model

import kotlinx.serialization.Serializable

/** Whether the user asked for a video file or an audio-only extraction. */
@Serializable
enum class MediaKind(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    ;

    companion object {
        fun fromName(name: String?): MediaKind =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: VIDEO
    }
}

/** Target resolution for video downloads. [maxHeight] == null means "best available". */
@Serializable
enum class VideoQuality(val label: String, val maxHeight: Int?) {
    AUTO("Best", null),
    P2160("4K", 2160),
    P1440("1440p", 1440),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
    P360("360p", 360),
    ;

    companion object {
        fun fromName(name: String?): VideoQuality =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: AUTO

        fun fromHeight(height: Int): VideoQuality? = when {
            height >= 2000 -> P2160
            height >= 1400 -> P1440
            height >= 1000 -> P1080
            height >= 700 -> P720
            height >= 470 -> P480
            height >= 350 -> P360
            else -> null
        }
    }
}

/** Audio container / codec used for audio-only downloads. */
@Serializable
enum class AudioFormat(val label: String, val extension: String, val mimeType: String) {
    M4A("M4A", "m4a", "audio/mp4"),
    MP3("MP3", "mp3", "audio/mpeg"),
    OPUS("Opus", "opus", "audio/ogg"),
    FLAC("FLAC", "flac", "audio/flac"),
    WAV("WAV", "wav", "audio/wav"),
    ;

    companion object {
        fun fromName(name: String?): AudioFormat =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: M4A
    }
}

/**
 * A fully specified download. Serialized into the foreground service intent so
 * the service never depends on in-memory UI state.
 */
@Serializable
data class DownloadRequest(
    val url: String,
    val platform: String,
    val title: String,
    val uploader: String? = null,
    val thumbnailUrl: String? = null,
    val kind: MediaKind = MediaKind.VIDEO,
    val quality: VideoQuality = VideoQuality.AUTO,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val durationSeconds: Int = 0,
    val webpageUrl: String = url,
    val mediaId: String? = null,
) {
    val platformEnum: Platform get() = Platform.fromName(platform)

    companion object {
        fun fromMetadata(
            metadata: VideoMetadata,
            kind: MediaKind,
            quality: VideoQuality,
            audioFormat: AudioFormat,
        ): DownloadRequest = DownloadRequest(
            url = metadata.url,
            platform = metadata.platform.name,
            title = metadata.title,
            uploader = metadata.uploader,
            thumbnailUrl = metadata.thumbnailUrl,
            kind = kind,
            quality = quality,
            audioFormat = audioFormat,
            durationSeconds = metadata.durationSeconds,
            webpageUrl = metadata.webpageUrl,
            mediaId = metadata.mediaId,
        )
    }
}

/** Result of a successful engine download, before it is exported to MediaStore. */
data class DownloadedMedia(
    val file: java.io.File,
    val kind: MediaKind,
    val mimeType: String,
    val extension: String,
)
