package com.clipvault.app.diagnostics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.clipvault.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device crash and error log.
 *
 * ClipVault has no backend and no analytics, so when something breaks on a
 * user's phone the only honest way to find out is to let them hand us the log.
 * This records uncaught exceptions and engine failures to
 * `filesDir/diagnostics/last-crash.txt` plus a rolling `events.log`, then the
 * Settings screen can copy or share it into a GitHub issue.
 *
 * Privacy: the report contains the stack trace, app/build/device metadata and
 * the last few ClipVault log lines. It never reads other apps' data, and it is
 * only ever shared when the user taps Share.
 */
object Diagnostics {

    private const val TAG = "Diagnostics"
    private const val DIR = "diagnostics"
    private const val CRASH_FILE = "last-crash.txt"
    private const val EVENTS_FILE = "events.log"
    private const val MAX_EVENTS_BYTES = 128 * 1024

    private val installed = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor()
    private val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val _lastCrash = MutableStateFlow<String?>(null)

    /** The most recent crash report, or null when none has been recorded. */
    val lastCrash: StateFlow<String?> = _lastCrash.asStateFlow()

    /**
     * Installs the uncaught-exception handler. Call once, first thing in
     * Application.onCreate, before anything else can throw.
     */
    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val app = context.applicationContext
        _lastCrash.value = readCrashFile(app)

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrash(app, thread.name, throwable) }
                .onFailure { Log.e(TAG, "Could not persist the crash report", it) }
            // Always let the platform handle it, so behaviour is unchanged.
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** Records a handled error worth remembering (engine boot, media save, update). */
    fun record(context: Context, area: String, throwable: Throwable? = null, detail: String? = null) {
        val app = context.applicationContext
        executor.execute {
            runCatching {
                val entry = buildString {
                    append(timestamp.format(Date()))
                    append("  [").append(area).append("] ")
                    append(detail ?: throwable?.message ?: "no detail")
                    if (throwable != null) {
                        append('\n').append(stackOf(throwable).prependIndent("    "))
                    }
                    append('\n')
                }
                appendEvent(app, entry)
            }
        }
    }

    /** A complete, human-readable report for the Share/Copy buttons. */
    fun buildReport(context: Context): String {
        val app = context.applicationContext
        val crash = readCrashFile(app)
        val events = readEvents(app)
        return buildString {
            appendLine("## ClipVault diagnostic report")
            appendLine()
            appendLine("Generated: ${timestamp.format(Date())}")
            appendLine()
            appendLine("### App")
            appendLine("- version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("- engine: yt-dlp ${BuildConfig.YTDLP_VERSION}")
            appendLine("- package: ${app.packageName}")
            appendLine()
            appendLine("### Device")
            appendLine("- model: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("- android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("- abis: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine()
            appendLine("### Last crash")
            appendLine(crash?.trim()?.ifBlank { null } ?: "None recorded.")
            appendLine()
            appendLine("### Recent events")
            appendLine(events?.trim()?.ifBlank { null } ?: "None recorded.")
        }
    }

    /** True when there is anything worth reporting. */
    fun hasReport(context: Context): Boolean {
        val app = context.applicationContext
        return readCrashFile(app) != null || readEvents(app) != null
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        val dir = File(app.filesDir, DIR)
        runCatching { File(dir, CRASH_FILE).delete() }
        runCatching { File(dir, EVENTS_FILE).delete() }
        _lastCrash.value = null
    }

    // -----------------------------------------------------------------------
    // Sharing
    // -----------------------------------------------------------------------

    /** Writes the report to a cache file and opens the system share sheet. */
    fun share(context: Context, subject: String): Intent? {
        val file = writeReportFile(context) ?: return null
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        }.getOrNull() ?: return null

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, buildReport(context))
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, "report", uri)
        }
        return Intent.createChooser(send, subject).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun writeReportFile(context: Context): File? = runCatching {
        val dir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        File(dir, "clipvault-report.txt").apply { writeText(buildReport(context)) }
    }.getOrNull()

    // -----------------------------------------------------------------------
    // Storage
    // -----------------------------------------------------------------------

    private fun writeCrash(context: Context, threadName: String, throwable: Throwable) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val body = buildString {
            appendLine("Time: ${timestamp.format(Date())}")
            appendLine("Thread: $threadName")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / API ${Build.VERSION.SDK_INT}")
            appendLine()
            append(stackOf(throwable))
        }
        runCatching { File(dir, CRASH_FILE).writeText(body) }
        _lastCrash.value = body
        // Also append to the rolling log, so an older crash is not lost.
        runCatching { appendEvent(context, "CRASH on $threadName: ${throwable::class.java.name}\n") }
    }

    private fun appendEvent(context: Context, entry: String) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, EVENTS_FILE)
        if (file.exists() && file.length() > MAX_EVENTS_BYTES) {
            // Keep the tail: rotate by dropping the oldest half.
            val kept = runCatching {
                file.readLines().let { lines -> lines.drop(lines.size / 2) }
            }.getOrDefault(emptyList())
            runCatching { file.writeText(kept.joinToString("\n") + "\n") }
        }
        runCatching { file.appendText(entry) }
    }

    private fun readCrashFile(context: Context): String? =
        runCatching { File(File(context.filesDir, DIR), CRASH_FILE).takeIf { it.exists() }?.readText() }
            .getOrNull()?.takeIf { it.isNotBlank() }

    private fun readEvents(context: Context): String? =
        runCatching { File(File(context.filesDir, DIR), EVENTS_FILE).takeIf { it.exists() }?.readText() }
            .getOrNull()?.takeIf { it.isNotBlank() }

    private fun stackOf(throwable: Throwable): String {
        val writer = StringWriter()
        PrintWriter(writer).use { throwable.printStackTrace(it) }
        return writer.toString()
    }
}
