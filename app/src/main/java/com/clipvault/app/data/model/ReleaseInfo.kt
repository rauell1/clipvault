package com.clipvault.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Raw GitHub Releases API payload (only the fields ClipVault needs).
 * https://docs.github.com/en/rest/releases/releases#get-the-latest-release
 */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
    @SerialName("content_type") val contentType: String = "",
)

/** Clean, UI-facing representation of a release that can be installed. */
data class ReleaseInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val publishedAt: String,
    val apkUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val apkIsUniversal: Boolean,
) {
    val hasApk: Boolean get() = !apkUrl.isNullOrBlank()
    val notesPreview: String
        get() = notes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(12)
            .joinToString("\n")
            .take(1_200)
}

/**
 * Semantic-version helper that tolerates the tag formats GitHub users actually
 * push: `v1.2.3`, `1.2.3`, `v1.2.3-beta.1`, `v1.2`, `2024.10.01`, `v1.0.0.4`.
 */
object SemVer : Comparator<String> {

    data class Parsed(val parts: List<Int>, val prerelease: String?) {
        val isPrerelease: Boolean get() = !prerelease.isNullOrBlank()
    }

    fun parse(raw: String?): Parsed {
        val cleaned = raw.orEmpty().trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return Parsed(emptyList(), null)
        val (core, pre) = if ('-' in cleaned) {
            cleaned.substringBefore('-') to cleaned.substringAfter('-', "").ifBlank { null }
        } else {
            cleaned to null
        }
        val parts = core.split('.', '+', '_')
            .mapNotNull { token -> token.takeWhile { it.isDigit() }.toIntOrNull() }
        return Parsed(parts, pre)
    }

    /** Returns > 0 when [a] is newer than [b], < 0 when older, 0 when equal. */
    override fun compare(a: String, b: String): Int {
        val left = parse(a)
        val right = parse(b)
        val size = maxOf(left.parts.size, right.parts.size)
        for (index in 0 until size) {
            val l = left.parts.getOrElse(index) { 0 }
            val r = right.parts.getOrElse(index) { 0 }
            if (l != r) return l.compareTo(r)
        }
        // Same numeric core: a final release outranks any prerelease, and
        // prereleases are ordered identifier by identifier (SemVer 2.0 §11).
        return when {
            left.isPrerelease && right.isPrerelease -> comparePrerelease(left.prerelease!!, right.prerelease!!)
            left.isPrerelease -> -1
            right.isPrerelease -> 1
            else -> 0
        }
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    private fun comparePrerelease(a: String, b: String): Int {
        val left = a.split('.')
        val right = b.split('.')
        for (index in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrNull(index) ?: return -1
            val r = right.getOrNull(index) ?: return 1
            val lNum = l.toIntOrNull()
            val rNum = r.toIntOrNull()
            val result = when {
                lNum != null && rNum != null -> lNum.compareTo(rNum)
                lNum != null -> -1              // numeric identifiers rank lower
                rNum != null -> 1
                else -> l.compareTo(r)
            }
            if (result != 0) return result
        }
        return 0
    }
}
