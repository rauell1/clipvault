package com.clipvault.app.data.model

/**
 * Everything ClipVault learned about a link before downloading it.
 * Produced by [com.clipvault.app.engine.VideoEngine.fetchMetadata].
 */
data class VideoMetadata(
    val url: String,
    val platform: Platform,
    val title: String,
    val uploader: String? = null,
    val durationSeconds: Int = 0,
    val thumbnailUrl: String? = null,
    val webpageUrl: String = url,
    val mediaId: String? = null,
    val extractor: String? = null,
    val viewCount: Long? = null,
    val uploadDate: String? = null,
    val availableHeights: List<Int> = emptyList(),
    val hasAudioOnlyFormat: Boolean = false,
    val approxSizeBytes: Long = 0L,
    val description: String? = null,
) {
    val isLiveOrUnknown: Boolean get() = durationSeconds <= 0

    val bestHeight: Int? get() = availableHeights.firstOrNull()

    /** Heights worth offering in the picker, capped to what the source provides. */
    fun qualityOptions(): List<VideoQuality> {
        val heights = availableHeights.filter { it in 144..4320 }
        if (heights.isEmpty()) return listOf(VideoQuality.AUTO, VideoQuality.P1080, VideoQuality.P720, VideoQuality.P480)
        return buildList {
            add(VideoQuality.AUTO)
            heights.forEach { height ->
                VideoQuality.fromHeight(height)?.let { quality ->
                    if (none { it == quality }) add(quality)
                }
            }
        }.sortedByDescending { it.maxHeight ?: Int.MAX_VALUE }
    }
}
