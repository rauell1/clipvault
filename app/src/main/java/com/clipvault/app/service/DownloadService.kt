package com.clipvault.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.clipvault.app.data.db.DownloadEntity
import com.clipvault.app.data.db.DownloadHistoryRepository
import com.clipvault.app.data.model.DownloadRequest
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.prefs.SettingsStore
import com.clipvault.app.engine.ErrorMapper
import com.clipvault.app.engine.MediaSaver
import com.clipvault.app.engine.VideoEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Foreground service (type: dataSync) that owns the actual download.
 *
 * It outlives the activity, shows live progress in a notification with a Cancel
 * action, exports the finished file to MediaStore, and writes the history row.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val engine by lazy { VideoEngine.get(this) }
    private val saver by lazy { MediaSaver(this) }
    private val settingsStore by lazy { SettingsStore(this) }
    private val history by lazy { DownloadHistoryRepository.of(this) }

    private var downloadJob: Job? = null
    private var currentProcessId: String? = null
    private var currentItemId: String? = null
    @Volatile private var cancelled = false

    /** True once startForeground() succeeded for this service instance. */
    private var isForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        ActiveDownloads.clearFinished()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_CANCEL -> handleCancel()
            else -> stopIfIdle()
        }
        return START_NOT_STICKY
    }

    // -----------------------------------------------------------------------
    // Start / cancel
    // -----------------------------------------------------------------------

    private fun handleStart(intent: Intent) {
        val payload = intent.getStringExtra(EXTRA_REQUEST)
        if (payload.isNullOrBlank()) {
            stopSelf()
            return
        }
        val request = runCatching { json.decodeFromString<DownloadRequest>(payload) }.getOrNull()
        if (request == null) {
            Log.w(TAG, "Malformed download request")
            stopSelf()
            return
        }

        if (downloadJob?.isActive == true) {
            // Queue is intentionally single-flight: yt-dlp spawns a full Python
            // runtime and running several is both slow and battery hostile.
            Log.w(TAG, "A download is already running; refusing new request")
            NotificationHelper.notifyResult(
                this,
                NotificationHelper.buildResult(
                    context = this,
                    title = request.title,
                    success = false,
                    savedName = null,
                    fileUri = null,
                    mimeType = null,
                    message = ErrorMapper.alreadyRunning().fullMessage,
                ),
            )
            stopSelf()
            return
        }

        val itemId = UUID.randomUUID().toString()
        val item = ActiveDownloads.Item(
            id = itemId,
            request = request,
            title = request.title,
            platform = request.platformEnum,
            kind = request.kind,
            stage = ActiveDownloads.Stage.QUEUED,
        )
        ActiveDownloads.start(item)
        currentItemId = itemId
        cancelled = false

        // Promote to foreground *immediately* (before launching the coroutine) so
        // startForegroundService() always gets its startForeground() in time.
        startAsForeground(request.title, request.kind)
        downloadJob = scope.launch { runDownload(request, itemId) }
    }

    private fun handleCancel() {
        cancelled = true
        currentProcessId?.let { processId -> engine.cancel(processId) }
        downloadJob?.cancel()
        currentItemId?.let { id ->
            ActiveDownloads.update(id) { item ->
                item.copy(stage = ActiveDownloads.Stage.CANCELLED, message = "Cancelled")
            }
        }
        engine.cleanWorkDir()
        stopForegroundCompat()
        stopSelf()
    }

    private fun startAsForeground(title: String, kind: MediaKind) {
        val notification = NotificationHelper.buildProgress(this, title, 0, -1, kind)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID_PROGRESS, notification)
        }
        isForeground = true
    }

    // -----------------------------------------------------------------------
    // Download pipeline
    // -----------------------------------------------------------------------

    private suspend fun runDownload(request: DownloadRequest, itemId: String) {
        val settings = settingsStore.settings.first()
        val workDir = File(cacheDir, "clipvault-work/${System.currentTimeMillis()}")
        var wakeLock: PowerManager.WakeLock? = null
        val processId = "clipvault-${request.mediaId ?: itemId}"

        try {
            if (settings.wifiOnly && !isOnWifi()) {
                fail(itemId, ErrorMapper.wifiRequired(), request)
                return
            }

            wakeLock = acquireWakeLock()
            currentProcessId = processId

            ActiveDownloads.update(itemId) {
                it.copy(stage = ActiveDownloads.Stage.DOWNLOADING, message = "Connecting…")
            }

            val media = engine.download(
                request = request,
                settings = settings,
                processId = processId,
                outputDir = workDir,
                listener = { percent, etaSeconds, line ->
                    ActiveDownloads.update(itemId) { item ->
                        val stage = if (percent >= 100 || line.contains("[Merger]") || line.contains("[ExtractAudio]")) {
                            ActiveDownloads.Stage.PROCESSING
                        } else {
                            ActiveDownloads.Stage.DOWNLOADING
                        }
                        item.copy(
                            progress = percent.coerceIn(0, 100),
                            etaSeconds = etaSeconds,
                            stage = stage,
                        )
                    }
                    pushProgressNotification(request, percent, etaSeconds)
                },
            ).getOrElse { throwable ->
                val userFacing = (throwable as? VideoEngine.EngineException)?.userFacing
                    ?: ErrorMapper.map(throwable, request.platformEnum)
                fail(itemId, userFacing, request)
                return
            }

            ActiveDownloads.update(itemId) {
                it.copy(stage = ActiveDownloads.Stage.SAVING, progress = 100, message = "Saving to gallery…")
            }

            val saved = withContext(Dispatchers.IO) { saver.save(media) }.getOrElse { throwable ->
                val userFacing = ErrorMapper.map(throwable, request.platformEnum)
                fail(itemId, userFacing, request)
                return
            }

            // History row
            val entity = DownloadEntity(
                fileUri = saved.uri,
                displayName = saved.displayName,
                title = request.title,
                uploader = request.uploader,
                platform = request.platformEnum.name,
                sourceUrl = request.webpageUrl,
                thumbnailUrl = request.thumbnailUrl,
                kind = request.kind.name,
                quality = if (request.kind == MediaKind.VIDEO) request.quality.name else request.audioFormat.name,
                mimeType = saved.mimeType,
                sizeBytes = saved.sizeBytes,
                durationSeconds = request.durationSeconds,
                relativePath = saved.relativePath,
                createdAt = System.currentTimeMillis(),
            )
            withContext(Dispatchers.IO) { runCatching { history.insert(entity) } }

            ActiveDownloads.update(itemId) {
                it.copy(
                    stage = ActiveDownloads.Stage.COMPLETED,
                    progress = 100,
                    etaSeconds = -1,
                    savedUri = saved.uri,
                    savedName = saved.displayName,
                    savedSizeBytes = saved.sizeBytes,
                    message = null,
                )
            }

            NotificationHelper.notifyResult(
                this,
                NotificationHelper.buildResult(
                    context = this,
                    title = request.title,
                    success = true,
                    savedName = saved.displayName,
                    fileUri = saved.uri,
                    mimeType = saved.mimeType,
                    message = null,
                ),
            )

            // Settings -> "When a download finishes"
            launchPostDownloadAction(settings.postDownloadAction, saved.uri, saved.mimeType, request.title)
        } catch (cancellation: CancellationException) {
            ActiveDownloads.update(itemId) {
                it.copy(stage = ActiveDownloads.Stage.CANCELLED, message = "Cancelled")
            }
            throw cancellation
        } catch (throwable: Throwable) {
            Log.e(TAG, "Download failed", throwable)
            com.clipvault.app.diagnostics.Diagnostics.record(
                this,
                "download",
                throwable,
                "platform=${request.platform} kind=${request.kind} url=${request.webpageUrl}",
            )
            val userFacing = (throwable as? VideoEngine.EngineException)?.userFacing
                ?: ErrorMapper.map(throwable, request.platformEnum)
            fail(itemId, userFacing, request)
        } finally {
            runCatching { workDir.deleteRecursively() }
            runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
            currentProcessId = null
            // Only tear down when the download really ended. A cancellation
            // delivered from handleCancel() must not stop a newer download.
            if (!cancelled) {
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    /**
     * Opening the gallery/player right after a save is what most users expect.
     * Both intents launch with NEW_TASK because the service has no activity.
     */
    private fun launchPostDownloadAction(
        action: com.clipvault.app.data.prefs.PostDownloadAction,
        uri: String,
        mimeType: String,
        title: String,
    ) {
        val intent = when (action) {
            com.clipvault.app.data.prefs.PostDownloadAction.OPEN ->
                com.clipvault.app.engine.MediaIntents.open(this, uri, mimeType)
            com.clipvault.app.data.prefs.PostDownloadAction.SHARE ->
                com.clipvault.app.engine.MediaIntents.share(this, uri, mimeType, title)
            com.clipvault.app.data.prefs.PostDownloadAction.NONE -> null
        } ?: return
        runCatching { startActivity(intent) }
            .onFailure { Log.w(TAG, "Post-download action could not be launched", it) }
    }

    private fun fail(itemId: String, error: ErrorMapper.UserFacingError, request: DownloadRequest) {
        ActiveDownloads.update(itemId) {
            it.copy(stage = ActiveDownloads.Stage.FAILED, message = error.fullMessage)
        }
        NotificationHelper.notifyResult(
            this,
            NotificationHelper.buildResult(
                context = this,
                title = request.title,
                success = false,
                savedName = null,
                fileUri = null,
                mimeType = null,
                message = error.fullMessage,
            ),
        )
    }

    private fun pushProgressNotification(request: DownloadRequest, percent: Int, eta: Long) {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        runCatching {
            manager.notify(
                NotificationHelper.NOTIFICATION_ID_PROGRESS,
                NotificationHelper.buildProgress(this, request.title, percent, eta, request.kind),
            )
        }
    }

    private fun stopForegroundCompat() {
        if (!isForeground) {
            // Never called into foreground (e.g. the app was killed mid-start).
            runCatching { stopSelf() }
            return
        }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        isForeground = false
    }

    private fun stopIfIdle() {
        if (downloadJob?.isActive != true) stopSelf()
    }

    private fun acquireWakeLock(): PowerManager.WakeLock? = runCatching {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClipVault:download")
            .apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
    }.getOrNull()

    private fun isOnWifi(): Boolean {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DownloadService"
        private const val WAKE_LOCK_TIMEOUT_MS = 60L * 60L * 1000L // 1 hour

        const val ACTION_START = "com.clipvault.app.action.START_DOWNLOAD"
        const val ACTION_CANCEL = "com.clipvault.app.action.CANCEL_DOWNLOAD"
        const val EXTRA_REQUEST = "com.clipvault.app.extra.REQUEST"

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** Serializes the request, starts the service and promotes it to foreground. */
        fun start(context: Context, request: DownloadRequest) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_REQUEST, json.encodeToString(DownloadRequest.serializer(), request))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancel(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply { action = ACTION_CANCEL }
            runCatching { context.startService(intent) }
        }

    }
}
