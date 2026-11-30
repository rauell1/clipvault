package com.clipvault.app.engine

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Builds the VIEW / SEND intents used to open and share saved media. */
object MediaIntents {

    private const val MIME_APK = "application/vnd.android.package-archive"

    /** The <queries> block in the manifest is broad, but stay defensive anyway. */
    private fun canResolve(context: Context, intent: Intent): Boolean =
        runCatching { intent.resolveActivity(context.packageManager) != null }.getOrDefault(false)

    fun open(context: Context, uriString: String, mimeType: String): Intent? {
        val uri = toReadableUri(context, uriString) ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("media", uri)
        }.let { intent -> intent.takeIf { canResolve(context, it) } ?: fallbackChooserIntent(context, uri, mimeType) }
    }

    fun share(context: Context, uriString: String, mimeType: String, title: String?): Intent? {
        val uri = toReadableUri(context, uriString) ?: return null
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            title?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("media", uri)
        }
        return Intent.createChooser(send, title).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }

    fun shareLink(context: Context, url: String, title: String?): Intent =
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
                title?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
            },
            title,
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    fun openBrowser(context: Context, url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    fun installApk(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, MIME_APK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("apk", uri)
        }
    }

    /**
     * content:// URIs pass straight through. file:// URIs (only produced on
     * API 26-28, where media lives in the public Movies/Music folders) are
     * copied into the app's FileProvider cache so *any* target app can read them
     * with a temporary grant, regardless of its own storage permissions.
     */
    fun toReadableUri(context: Context, uriString: String): Uri? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme == "content") return uri
        val file = uri.path?.let { File(it) } ?: return uri
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse {
            runCatching {
                val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
                val shared = File(sharedDir, file.name)
                if (!shared.exists() || shared.length() != file.length()) {
                    file.inputStream().use { input ->
                        shared.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shared)
            }.getOrNull()
        }
    }

    private fun fallbackChooserIntent(context: Context, uri: Uri, mimeType: String): Intent? {
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("media", uri)
        }
        return runCatching { Intent.createChooser(view, null) }.getOrNull()
    }
}
