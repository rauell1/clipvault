package com.clipvault.app

import android.app.Application
import android.util.Log
import com.clipvault.app.data.model.ReleaseInfo
import com.clipvault.app.diagnostics.Diagnostics
import com.clipvault.app.data.prefs.SettingsStore
import com.clipvault.app.engine.MediaSaver
import com.clipvault.app.engine.VideoEngine
import com.clipvault.app.service.NotificationHelper
import com.clipvault.app.updater.GitHubReleaseUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/**
 * Application entry point.
 *
 * Starts the bundled yt-dlp / FFmpeg / aria2c stack off the main thread so the
 * first screen is interactive immediately, and performs best-effort housekeeping
 * (stale cache cleanup, engine refresh on launch).
 */
class ClipVaultApp : Application() {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settingsStore: SettingsStore
        private set

    @Volatile
    var engineBootError: String? = null
        private set

    @Volatile
    var engineReady: Boolean = false
        private set

    /**
     * A newer ClipVault found by the launch-time check. The UI shows a dialog for
     * it once; [consumedLaunchUpdate] clears it.
     */
    private val _pendingLaunchUpdate = MutableStateFlow<ReleaseInfo?>(null)
    val pendingLaunchUpdate: StateFlow<ReleaseInfo?> = _pendingLaunchUpdate.asStateFlow()

    fun consumeLaunchUpdate() {
        _pendingLaunchUpdate.value = null
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // First: capture crashes before anything else can throw.
        Diagnostics.install(this)
        settingsStore = SettingsStore(this)

        NotificationHelper.ensureChannels(this)

        // The native engine needs a few hundred ms to unpack Python on first run.
        applicationScope.launch {
            try {
                val engine = VideoEngine.get(this@ClipVaultApp)
                val result = engine.ensureInitialized()
                engineReady = result.isSuccess
                engineBootError = result.exceptionOrNull()?.let { throwable ->
                    Log.e(TAG, "Engine boot failed", throwable)
                    Diagnostics.record(this@ClipVaultApp, "engine-boot", throwable)
                    throwable.message ?: throwable::class.java.simpleName
                }
                if (result.isSuccess) {
                    maybeUpdateEngineOnLaunch(engine)
                }
            } catch (throwable: Throwable) {
                Log.e(TAG, "Unexpected engine boot failure", throwable)
                engineBootError = throwable.message
            }
        }

        applicationScope.launch { restoreQuickCapture() }
        applicationScope.launch { housekeeping() }
        applicationScope.launch { checkForAppUpdateOnLaunch() }
    }

    /** The capture bubble does not auto-start after a reboot or an update. */
    private suspend fun restoreQuickCapture() {
        val settings = runCatching { settingsStore.settings.first() }.getOrNull() ?: return
        if (!settings.quickCaptureEnabled) return
        if (!com.clipvault.app.service.QuickCaptureService.canDrawOverlays(this)) return
        runCatching { com.clipvault.app.service.QuickCaptureService.start(this) }
    }

    private suspend fun maybeUpdateEngineOnLaunch(engine: VideoEngine) {
        val settings = runCatching { settingsStore.settings.first() }.getOrNull() ?: return
        if (!settings.updateEngineOnLaunch) return
        val now = System.currentTimeMillis()
        val sixHours = 6 * 60 * 60 * 1000L
        if (now - settings.lastEngineUpdateCheckEpochMs < sixHours) return
        runCatching {
            engine.updateEngine(settings.ytdlpChannel)
            settingsStore.markEngineUpdateCheck(now)
        }.onFailure { Log.w(TAG, "Background engine update failed", it) }
    }

    /**
     * Honors Settings -> "Check on launch". Runs at most once per 12 hours so
     * reopening the app does not hammer the GitHub API (60 req/h unauthenticated).
     */
    private suspend fun checkForAppUpdateOnLaunch() {
        val settings = runCatching { settingsStore.settings.first() }.getOrNull() ?: return
        if (!settings.autoCheckUpdates) return
        val slug = settings.githubSlug ?: return

        val prefs = getSharedPreferences(PREFS_UPDATE, MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        val twelveHours = 12L * 60 * 60 * 1000
        if (System.currentTimeMillis() - lastCheck < twelveHours) return

        val owner = settings.githubOwner.trim()
        val repo = settings.githubRepo.trim()
        val result = runCatching {
            GitHubReleaseUpdater(this@ClipVaultApp).checkForUpdate(owner, repo)
        }.getOrNull() ?: return

        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, System.currentTimeMillis()).apply()
        Log.d(TAG, "Launch update check for $slug: available=${result.updateAvailable}")
        if (result.updateAvailable) {
            _pendingLaunchUpdate.value = result.release
        }
    }

    private suspend fun housekeeping() {
        // Old APK downloads in the update cache
        runCatching {
            File(cacheDir, "updates").listFiles()?.forEach { file ->
                if (System.currentTimeMillis() - file.lastModified() > 7L * 24 * 60 * 60 * 1000) {
                    file.delete()
                }
            }
        }
        // Abandoned work dirs from crashed downloads
        runCatching {
            File(cacheDir, "clipvault-work").listFiles()?.forEach { dir ->
                if (System.currentTimeMillis() - dir.lastModified() > 24L * 60 * 60 * 1000) {
                    dir.deleteRecursively()
                }
            }
        }
    }

    /** Warms up the engine (used from MainActivity so the first fetch is fast). */
    fun warmUpEngine() {
        applicationScope.launch {
            val result = VideoEngine.get(this@ClipVaultApp).ensureInitialized()
            engineReady = result.isSuccess
            engineBootError = result.exceptionOrNull()?.message
        }
    }

    companion object {
        private const val TAG = "ClipVaultApp"
        private const val PREFS_UPDATE = "clipvault_update"
        private const val KEY_LAST_UPDATE_CHECK = "last_launch_check"

        @Volatile
        private lateinit var instance: ClipVaultApp

        fun get(): ClipVaultApp = instance

        fun mediaSaver(): MediaSaver = MediaSaver(instance)

        fun updater(): GitHubReleaseUpdater = GitHubReleaseUpdater(instance)
    }
}
