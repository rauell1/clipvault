package com.clipvault.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clipvault.app.BuildConfig
import com.clipvault.app.ClipVaultApp
import com.clipvault.app.diagnostics.Diagnostics
import com.clipvault.app.service.QuickCaptureService
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.ReleaseInfo
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.data.prefs.AppSettings
import com.clipvault.app.data.prefs.CookieStore
import com.clipvault.app.data.prefs.EngineChannel
import com.clipvault.app.data.prefs.PostDownloadAction
import com.clipvault.app.data.prefs.SettingsStore
import com.clipvault.app.data.prefs.ThemeMode
import com.clipvault.app.engine.VideoEngine
import com.clipvault.app.updater.GitHubReleaseUpdater
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val engineVersion: String = "—",
    val engineUpdateState: EngineUpdateState = EngineUpdateState.Idle,
    val cookieEditorOpen: Boolean = false,
    val cookieDraft: String = "",
    val message: String? = null,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val checkState: UpdateCheckState = UpdateCheckState.Idle,
    val updatePermissionGranted: Boolean = true,
    val installState: InstallState = InstallState.Idle,
    /** Pref switch for the floating capture bubble. */
    val quickCaptureEnabled: Boolean = false,
    /** Whether the OS actually grants SYSTEM_ALERT_WINDOW right now. */
    val overlayPermissionGranted: Boolean = false,
    /** True when a crash or handled error has been recorded. */
    val hasDiagnostics: Boolean = false,
)

sealed interface EngineUpdateState {
    data object Idle : EngineUpdateState
    data object Working : EngineUpdateState
    data class Done(val alreadyLatest: Boolean) : EngineUpdateState
    data class Failed(val message: String) : EngineUpdateState
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class Available(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckState
    data class Latest(val currentVersion: String) : UpdateCheckState
    data class Failed(val message: String) : UpdateCheckState
}

sealed interface InstallState {
    data object Idle : InstallState
    data class Downloading(val percent: Int) : InstallState
    data object ReadyToInstall : InstallState
    data class Failed(val message: String) : InstallState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ClipVaultApp
    private val store = SettingsStore(application)
    private val engine = VideoEngine.get(application)
    private val updater = GitHubReleaseUpdater(application)

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            store.settings.collect { settings ->
                _state.update {
                    it.copy(
                        settings = settings,
                        quickCaptureEnabled = settings.quickCaptureEnabled,
                    )
                }
            }
        }
        refreshEngineVersion()
        collectLaunchUpdate()
    }

    /** Promotes a launch-time update check into the same dialog the manual check uses. */
    private fun collectLaunchUpdate() {
        viewModelScope.launch {
            app.pendingLaunchUpdate.collect { release ->
                if (release == null) return@collect
                val current = _state.value.checkState
                if (current is UpdateCheckState.Available) return@collect
                _state.update { state ->
                    state.copy(
                        checkState = UpdateCheckState.Available(
                            release = release,
                            currentVersion = updater.currentVersionName(),
                        ),
                    )
                }
                app.consumeLaunchUpdate()
            }
        }
    }

    /** Called on resume: overlay permission and diagnostics change outside the app. */
    fun refreshSystemState(context: android.content.Context) {
        _state.update {
            it.copy(
                overlayPermissionGranted = QuickCaptureService.canDrawOverlays(context),
                hasDiagnostics = Diagnostics.hasReport(context),
            )
        }
    }

    // --- Quick capture (draw over other apps) ------------------------------

    /**
     * Turning the switch on is a two-step flow: the OS permission is granted in
     * Settings, so we deep-link there and let refreshSystemState() pick up the
     * result when the user comes back.
     */
    fun setQuickCaptureEnabled(enabled: Boolean, context: android.content.Context) {
        if (enabled) {
            if (!QuickCaptureService.canDrawOverlays(context)) {
                _state.update { it.copy(quickCaptureEnabled = true) }
                launch { store.setQuickCaptureEnabled(true) }
                QuickCaptureService.openOverlaySettings(context)
                return
            }
            _state.update { it.copy(quickCaptureEnabled = true, overlayPermissionGranted = true) }
            launch { store.setQuickCaptureEnabled(true) }
            QuickCaptureService.start(context)
        } else {
            _state.update { it.copy(quickCaptureEnabled = false) }
            launch { store.setQuickCaptureEnabled(false) }
            QuickCaptureService.stop(context)
        }
    }

    /** Starts or stops the bubble to match the saved preference and permission. */
    fun reconcileQuickCapture(context: android.content.Context) {
        val settings = _state.value.settings
        val granted = QuickCaptureService.canDrawOverlays(context)
        if (settings.quickCaptureEnabled && granted) {
            QuickCaptureService.start(context)
        } else {
            QuickCaptureService.stop(context)
        }
    }

    // --- Diagnostics -------------------------------------------------------

    fun shareDiagnostics(context: android.content.Context) {
        val subject = "ClipVault diagnostic report (${BuildConfig.VERSION_NAME})"
        Diagnostics.share(context, subject)?.let { intent ->
            runCatching { context.startActivity(intent) }
        }
    }

    fun clearDiagnostics(context: android.content.Context) {
        Diagnostics.clear(context)
        _state.update { it.copy(hasDiagnostics = false) }
    }

    fun refreshEngineVersion() {
        viewModelScope.launch(Dispatchers.IO) {
            val version = runCatching { engine.engineVersion() }.getOrDefault("bundled")
            _state.update { it.copy(engineVersion = version) }
        }
    }

    // --- Simple preference setters ----------------------------------------

    fun setDefaultQuality(quality: VideoQuality) = launch { store.setDefaultQuality(quality) }

    fun setAudioFormat(format: AudioFormat) = launch { store.setAudioFormat(format) }

    fun setThemeMode(mode: ThemeMode) = launch { store.setThemeMode(mode) }

    fun setWifiOnly(enabled: Boolean) = launch { store.setWifiOnly(enabled) }

    fun setPreferAria2(enabled: Boolean) = launch { store.setPreferAria2(enabled) }

    fun setRateLimit(kbps: Int) = launch { store.setRateLimit(kbps) }

    fun setEngineChannel(channel: EngineChannel) = launch { store.setEngineChannel(channel) }

    fun setAutoCheckUpdates(enabled: Boolean) = launch { store.setAutoCheckUpdates(enabled) }

    fun setPostDownloadAction(action: PostDownloadAction) = launch { store.setPostDownloadAction(action) }

    fun setUpdateEngineOnLaunch(enabled: Boolean) = launch { store.setUpdateEngineOnLaunch(enabled) }

    fun setGithubRepo(slug: String): Boolean {
        val trimmed = slug.trim()
        if (!GITHUB_REPO_SLUG.matches(trimmed)) {
            _state.update { it.copy(message = "Use a valid owner/repo name") }
            return false
        }
        launch {
            store.setGithubRepo(trimmed)
            _state.update { it.copy(message = "Update repository saved") }
        }
        return true
    }

    fun resetGithubRepo() {
        launch {
            store.resetGithubRepo()
            _state.update {
                it.copy(message = "Release repository reset to ${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}")
            }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    // --- Cookies ------------------------------------------------------------

    fun openCookieEditor() {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = CookieStore.read(getApplication()) ?: ""
            _state.update { it.copy(cookieEditorOpen = true, cookieDraft = existing) }
        }
    }

    fun updateCookieDraft(text: String) = _state.update { it.copy(cookieDraft = text) }

    fun closeCookieEditor() = _state.update { it.copy(cookieEditorOpen = false) }

    fun saveCookies() {
        val draft = _state.value.cookieDraft.trim()
        viewModelScope.launch(Dispatchers.IO) {
            store.setCookies(draft)
            _state.update {
                it.copy(
                    cookieEditorOpen = false,
                    message = if (draft.isBlank()) "Cookies cleared" else "Cookies saved",
                )
            }
        }
    }

    fun clearCookies() {
        viewModelScope.launch(Dispatchers.IO) {
            store.clearCookies()
            CookieStore.clear(getApplication())
            _state.update { it.copy(cookieEditorOpen = false, message = "Cookies cleared") }
        }
    }

    // --- Engine -------------------------------------------------------------

    fun updateEngine() {
        if (_state.value.engineUpdateState is EngineUpdateState.Working) return
        _state.update { it.copy(engineUpdateState = EngineUpdateState.Working) }
        viewModelScope.launch(Dispatchers.IO) {
            val channel = _state.value.settings.ytdlpChannel
            engine.updateEngine(channel)
                .onSuccess { status ->
                    store.markEngineUpdateCheck()
                    refreshEngineVersion()
                    _state.update { current ->
                        current.copy(
                            engineUpdateState = EngineUpdateState.Done(
                                alreadyLatest = status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE,
                            ),
                        )
                    }
                }
                .onFailure { throwable ->
                    _state.update { current ->
                        current.copy(
                            engineUpdateState = EngineUpdateState.Failed(
                                throwable.message ?: "Could not update the engine.",
                            ),
                        )
                    }
                }
        }
    }

    fun dismissEngineUpdateState() =
        _state.update { it.copy(engineUpdateState = EngineUpdateState.Idle) }

    // --- App update ---------------------------------------------------------

    fun checkForAppUpdate() {
        val settings = _state.value.settings
        val slug = settings.githubSlug
        if (slug == null) {
            _state.update {
                it.copy(
                    checkState = UpdateCheckState.Failed(
                        "Set the update repository below (owner/repo) to enable self-updates.",
                    ),
                )
            }
            return
        }
        if (_state.value.checkState is UpdateCheckState.Checking) return
        _state.update { it.copy(checkState = UpdateCheckState.Checking) }
        viewModelScope.launch(Dispatchers.IO) {
            val owner = settings.githubOwner.trim()
            val repo = settings.githubRepo.trim()
            val result = updater.checkForUpdate(owner, repo)
            _state.update {
                it.copy(
                    checkState = when {
                        result.error != null -> UpdateCheckState.Failed(result.error)
                        result.updateAvailable && result.release != null ->
                            UpdateCheckState.Available(result.release, result.currentVersion)
                        else -> UpdateCheckState.Latest(result.currentVersion)
                    },
                )
            }
        }
    }

    fun dismissCheckState() = _state.update { it.copy(checkState = UpdateCheckState.Idle) }

    fun downloadAndInstall(release: ReleaseInfo, host: android.content.Context? = null) {
        if (_state.value.installState is InstallState.Downloading) return
        if (!updater.canRequestPackageInstalls()) {
            updater.openInstallPermissionSettings()
            _state.update { it.copy(updatePermissionGranted = false) }
            return
        }
        _state.update { it.copy(installState = InstallState.Downloading(0)) }
        viewModelScope.launch(Dispatchers.IO) {
            updater.downloadApk(release) { percent, _, _ ->
                _state.update { it.copy(installState = InstallState.Downloading(percent)) }
            }.onSuccess { file: File ->
                _state.update { it.copy(installState = InstallState.ReadyToInstall) }
                updater.install(file, host ?: getApplication())
            }.onFailure { throwable ->
                _state.update {
                    it.copy(installState = InstallState.Failed(throwable.message ?: "Download failed."))
                }
            }
        }
    }

    fun dismissInstallState() = _state.update { it.copy(installState = InstallState.Idle) }

    fun refreshInstallPermission() {
        _state.update { it.copy(updatePermissionGranted = updater.canRequestPackageInstalls()) }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        val GITHUB_REPO_SLUG = Regex("[A-Za-z0-9-]+/[A-Za-z0-9_.-]+")
    }
}
