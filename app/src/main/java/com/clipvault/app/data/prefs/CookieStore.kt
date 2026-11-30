package com.clipvault.app.data.prefs

import android.content.Context
import java.io.File

/**
 * Deterministic location of the Netscape cookies file handed to yt-dlp.
 *
 * Keeping the path in one place means the settings screen (which writes the
 * file) and the engine (which reads it) can never disagree.
 */
object CookieStore {

    private const val FILE_NAME = "cookies.txt"
    private const val DIR_NAME = "ytdlp"

    fun cookiesFile(context: Context): File =
        File(File(context.applicationContext.filesDir, DIR_NAME), FILE_NAME)

    /** Absolute path of the cookies file, or null when no cookies were imported. */
    fun cookiesPath(context: Context): String? =
        cookiesFile(context).takeIf { it.isFile && it.length() > 0L }?.absolutePath

    fun hasCookies(context: Context): Boolean = cookiesPath(context) != null

    fun write(context: Context, content: String): String? {
        if (content.isBlank()) {
            clear(context)
            return null
        }
        val file = cookiesFile(context)
        file.parentFile?.mkdirs()
        file.writeText(content)
        runCatching {
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
        }
        return file.absolutePath
    }

    fun read(context: Context): String? =
        cookiesFile(context).takeIf { it.isFile }?.readText()

    fun clear(context: Context) {
        runCatching { cookiesFile(context).delete() }
    }
}
