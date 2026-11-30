package com.clipvault.app.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.clipvault.app.data.model.DownloadedMedia
import com.clipvault.app.data.model.MediaKind
import java.io.File

/**
 * Exports finished downloads into the device's public media collections using
 * Scoped Storage:
 *
 *   API 29+ : MediaStore.MediaColumns with RELATIVE_PATH ->
 *             Movies/ClipVault (video) and Music/ClipVault (audio)
 *   API 26-28: direct write to the public directories + MediaScanner
 *
 * No storage permission is required on API 29+; on API 26-28 the app holds
 * WRITE_EXTERNAL_STORAGE (declared with maxSdkVersion=28).
 */
class MediaSaver(private val context: Context) {

    data class SavedMedia(
        val uri: String,
        val displayName: String,
        val relativePath: String,
        val sizeBytes: Long,
        val mimeType: String,
    )

    fun save(media: DownloadedMedia): Result<SavedMedia> = runCatching {
        val fileName = sanitizeFileName(media.file.name)
        saveWithRetry(media, fileName)
    }

    private fun saveWithRetry(media: DownloadedMedia, fileName: String): SavedMedia {
        for (attempt in 0..MAX_RENAME_ATTEMPTS) {
            try {
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveViaMediaStore(media, fileNameWithSuffix(fileName, attempt))
                } else {
                    saveLegacy(media, fileName)
                }
            } catch (conflict: MediaStoreConflict) {
                // A file with this name already exists in the collection: retry
                // with "name (2).ext" before giving up.
                if (attempt == MAX_RENAME_ATTEMPTS) throw conflict.cause ?: conflict
            }
        }
        error("MediaStore kept reporting duplicate file names.")
    }

    /** Raised internally when MediaStore reports a duplicate display name. */
    private class MediaStoreConflict(cause: Throwable?) : Exception(cause)

    private fun fileNameWithSuffix(fileName: String, attempt: Int): String {
        if (attempt == 0) return fileName
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "")
        return if (extension.isBlank()) "$base ($attempt)" else "$base ($attempt).$extension"
    }

    private fun saveViaMediaStore(media: DownloadedMedia, fileName: String): SavedMedia {
        val isAudio = media.kind == MediaKind.AUDIO
        val relativePath = if (isAudio) "$AUDIO_DIR/" else "$VIDEO_DIR/"
        val collection: Uri = if (isAudio) {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, media.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath.removeSuffix("/"))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (isAudio) {
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = try {
            resolver.insert(collection, values)
        } catch (failure: IllegalStateException) {
            // MediaStore signals a duplicate display name with a very specific
            // IllegalStateException. Anything else is a genuine failure and must
            // not be retried 50 times.
            val text = failure.message.orEmpty()
            val isDuplicate = text.contains("unique file", ignoreCase = true) ||
                text.contains("already exists", ignoreCase = true)
            if (isDuplicate) throw MediaStoreConflict(failure) else throw failure
        } ?: error("MediaStore refused to create the destination entry.")

        try {
            resolver.openOutputStream(uri)?.use { output ->
                media.file.inputStream().use { input -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
            } ?: error("Could not open the MediaStore output stream.")

            val cleared = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, cleared, null, null)
        } catch (throwable: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw throwable
        }

        return SavedMedia(
            uri = uri.toString(),
            displayName = fileName,
            relativePath = relativePath.removeSuffix("/"),
            sizeBytes = media.file.length(),
            mimeType = media.mimeType,
        )
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(media: DownloadedMedia, fileName: String): SavedMedia {
        val isAudio = media.kind == MediaKind.AUDIO
        val baseDir = if (isAudio) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        } else {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        }
        val targetDir = File(baseDir, FOLDER_NAME).apply { mkdirs() }
        val target = uniqueFile(targetDir, fileName)
        media.file.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
        }
        android.media.MediaScannerConnection.scanFile(
            context,
            arrayOf(target.absolutePath),
            arrayOf(media.mimeType),
            null,
        )
        return SavedMedia(
            uri = Uri.fromFile(target).toString(),
            displayName = target.name,
            relativePath = (if (isAudio) "$AUDIO_DIR/" else "$VIDEO_DIR/").removeSuffix("/"),
            sizeBytes = target.length(),
            mimeType = media.mimeType,
        )
    }

    fun delete(savedUri: String): Boolean = runCatching {
        val uri = Uri.parse(savedUri)
        if (uri.scheme == "content") {
            context.contentResolver.delete(uri, null, null) > 0
        } else {
            File(uri.path.orEmpty()).delete()
        }
    }.getOrDefault(false)

    companion object {
        private const val MAX_RENAME_ATTEMPTS = 50

        const val FOLDER_NAME = "ClipVault"
        const val VIDEO_DIR = "Movies/$FOLDER_NAME"
        const val AUDIO_DIR = "Music/$FOLDER_NAME"

        private val illegalChars = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

        fun sanitizeFileName(raw: String): String {
            val cleaned = raw.replace(illegalChars, "_")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trim('.')
                .take(150)
            return cleaned.ifBlank { "clipvault_${System.currentTimeMillis()}" }
        }

        private fun uniqueFile(dir: File, fileName: String): File {
            var candidate = File(dir, fileName)
            if (!candidate.exists()) return candidate
            val base = fileName.substringBeforeLast('.', fileName)
            val extension = fileName.substringAfterLast('.', "")
            var index = 1
            while (candidate.exists() && index < 1_000) {
                val name = if (extension.isBlank()) "$base ($index)" else "$base ($index).$extension"
                candidate = File(dir, name)
                index++
            }
            return candidate
        }
    }
}
