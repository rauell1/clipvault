package com.clipvault.app.data.model

import com.clipvault.app.BuildConfig

/**
 * A source platform ClipVault knows how to talk to.
 *
 * [hosts] is used to classify a link; [extractorKeys] is used to cross-check the
 * extractor that yt-dlp reports (some links are redirected, e.g. t.co -> x.com).
 */
enum class Platform(
    val displayName: String,
    val shortName: String,
    val brandColor: Long,
    val hosts: Set<String>,
    val extractorKeys: Set<String>,
) {
    X(
        displayName = "X (Twitter)",
        shortName = "X",
        brandColor = 0xFFF2F2F7,
        hosts = setOf(
            "x.com", "www.x.com", "mobile.x.com",
            "twitter.com", "www.twitter.com", "mobile.twitter.com",
        ),
        extractorKeys = setOf("twitter", "twitterbroadcast", "twitcasting"),
    ),
    INSTAGRAM(
        displayName = "Instagram",
        shortName = "IG",
        brandColor = 0xFFE1306C,
        hosts = setOf(
            "instagram.com", "www.instagram.com", "m.instagram.com",
            "instagr.am", "www.instagr.am", "ig.me",
        ),
        extractorKeys = setOf("instagram"),
    ),
    TIKTOK(
        displayName = "TikTok",
        shortName = "TT",
        brandColor = 0xFF25F4EE,
        hosts = setOf(
            "tiktok.com", "www.tiktok.com", "m.tiktok.com",
            "vm.tiktok.com", "vt.tiktok.com", "vm.tiktok.com",
        ),
        extractorKeys = setOf("tiktok", "tiktokvod", "tiktoklive", "douyin"),
    ),
    LINKEDIN(
        displayName = "LinkedIn",
        shortName = "in",
        brandColor = 0xFF0A66C2,
        hosts = setOf(
            "linkedin.com", "www.linkedin.com", "m.linkedin.com",
            "lnkd.in", "www.lnkd.in",
        ),
        extractorKeys = setOf("linkedin"),
    ),
    YOUTUBE(
        displayName = "YouTube",
        shortName = "YT",
        brandColor = 0xFFFF3355,
        hosts = setOf(
            "youtube.com", "www.youtube.com", "m.youtube.com",
            "music.youtube.com", "youtu.be", "www.youtu.be",
            "youtube-nocookie.com", "www.youtube-nocookie.com",
        ),
        extractorKeys = setOf("youtube", "youtubetab", "youtubeshorts"),
    ),
    OTHER(
        displayName = "Generic link",
        shortName = "Link",
        brandColor = 0xFF9A9AA8,
        hosts = emptySet(),
        extractorKeys = emptySet(),
    ),
    ;

    val isPrimary: Boolean get() = this != OTHER

    companion object {
        /** Platforms shown in the "supported" row, in brand order. */
        val primary: List<Platform> = listOf(X, INSTAGRAM, TIKTOK, LINKEDIN, YOUTUBE)

        /**
         * What this particular build may advertise and process.
         *
         * GitHub builds (ENABLE_YOUTUBE = true) offer all five sources. Store
         * builds omit YouTube because Google Play policy prohibits apps that
         * download YouTube content, so the chip must not promise it either.
         */
        val available: List<Platform> = primary.filter { platform ->
            platform != YOUTUBE || BuildConfig.ENABLE_YOUTUBE
        }

        fun fromHost(host: String?): Platform {
            val normalized = host?.lowercase()?.removePrefix("www.") ?: return OTHER
            val raw = host.lowercase()
            return values().firstOrNull { platform ->
                raw in platform.hosts || normalized in platform.hosts
            } ?: OTHER
        }

        fun fromExtractorKey(key: String?): Platform {
            val normalized = key?.lowercase()?.replace("_", "") ?: return OTHER
            return values().firstOrNull { platform ->
                platform.extractorKeys.any { normalized.startsWith(it) }
            } ?: OTHER
        }

        fun fromName(name: String?): Platform =
            values().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OTHER
    }
}
