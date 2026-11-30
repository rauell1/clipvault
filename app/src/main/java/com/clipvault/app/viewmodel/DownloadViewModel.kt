package com.clipvault.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clipvault.app.ClipVaultApp
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.DownloadRequest
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.Platform
import com.clipvault.app.data.model.VideoMetadata
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.data.prefs.AppSettings
import com.clipvault.app.data.prefs.SettingsStore
import com.clipvault.app.engine.ErrorMapper
import com.clipvault.app.engine.UrlParser
import com.clipvault.app.engine.VideoEngine
import com.clipvault.app.service.ActiveDownloads
import com.clipvault.app.service.DownloadService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the download screen needs to render. */
data class DownloadUiState(
    val input: String = "",
    val settings: AppSettings = AppSettings(),
    val metadata: VideoMetadata? = null,
    val isFetching: Boolean = false,
    val error: String? = null,
    val errorNeedsCookies: Boolean = false,
    val selectedKind: MediaKind = MediaKind.VIDEO,
    val selectedQuality: VideoQuality = VideoQuality.AUTO,
    val selectedAudioFormat: AudioFormat = AudioFormat.M4A,
    val engineReady: Boolean = true,
    val engineMessage: String? = null,
    /** Set once the user picks a quality/format so we stop applying defaults. */
    val settingsTouched: Boolean = false,
) {
    val detectedPlatform get() = UrlParser.platformOf(input.takeIf { it.isNotBlank() })
    val canFetch: Boolean get() = input.isNotBlank() && !isFetching
    val canDownload: Boolean get() = metadata != null
    val qualityOptions: List<VideoQuality>
        get() = metadata?.qualityOptions() ?: listOf(
            VideoQuality.AUTO, VideoQuality.P1080, VideoQuality.P720, VideoQuality.P480,
        )
}

class DownloadViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ClipVaultApp
    private val engine = VideoEngine.get(application)
    private val settingsStore = SettingsStore(application)

    private val _state = MutableStateFlow(DownloadUiState())
    val state: StateFlow<DownloadUiState> = _state.asStateFlow()

    /** The item the banner should show (newest active, else the latest result). */
    val bannerItem: StateFlow<ActiveDownloads.Item?> = ActiveDownloads.items
        .combine(ActiveDownloads.latestId) { items, latest ->
            val active = items.values.firstOrNull { it.isActive }
            active
                ?: latest?.let { items[it] }
                ?: items.values.lastOrNull()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var fetchJob: Job? = null

    /** All items the service is tracking, active ones first. */
    private val activeDownloads: StateFlow<List<ActiveDownloads.Item>> =
        ActiveDownloads.items
            .let { flow ->
                combine(flow, ActiveDownloads.latestId) { items, latest ->
                    items.values.sortedWith(
                        compareByDescending<ActiveDownloads.Item> { it.isActive }
                            .thenByDescending { it.id == latest }
                            .thenByDescending { it.progress },
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _state.update { current ->
                    val firstLoad = current.settings != settings && !current.settingsTouched
                    current.copy(
                        settings = settings,
                        selectedQuality = if (firstLoad) settings.defaultQuality else current.selectedQuality,
                        selectedAudioFormat = if (firstLoad) settings.audioFormat else current.selectedAudioFormat,
                        selectedKind = current.selectedKind,
                    )
                }
            }
        }
        viewModelScope.launch {
            // Poll only until the engine is up; afterwards stop for good.
            _state.update { it.copy(engineReady = engine.isReady || app.engineReady) }
            while (!(_state.value.engineReady)) {
                delay(500)
                _state.update { it.copy(engineReady = engine.isReady || app.engineReady) }
            }
        }
        app.warmUpEngine()
    }

    // -----------------------------------------------------------------------
    // Input
    // -----------------------------------------------------------------------

    fun onInputChange(text: String) {
        val cleaned = if (text.length > MAX_INPUT) text.take(MAX_INPUT) else text
        _state.update {
            it.copy(
                input = cleaned,
                error = null,
                errorNeedsCookies = false,
                settingsTouched = true,
            )
        }
    }

    fun pasteFromClipboard(text: String?) {
        if (text.isNullOrBlank()) return
        val parsed = UrlParser.extract(text)
        val value = parsed?.url ?: text
        _state.update {
            it.copy(
                input = value,
                error = null,
                errorNeedsCookies = false,
                metadata = if (parsed != null) it.metadata else null,
            )
        }
        if (parsed != null) fetch()
    }

    fun clear() {
        fetchJob?.cancel()
        _state.update {
            DownloadUiState(
                settings = it.settings,
                selectedQuality = it.settings.defaultQuality,
                selectedAudioFormat = it.settings.audioFormat,
                selectedKind = it.selectedKind,
                engineReady = it.engineReady,
            )
        }
    }

    // -----------------------------------------------------------------------
    // Fetch
    // -----------------------------------------------------------------------

    fun fetch() {
        val current = _state.value
        if (current.isFetching) return
        val parsed = UrlParser.extract(current.input)
        if (parsed == null) {
            _state.update { it.copy(error = "Paste a link first.", errorNeedsCookies = false) }
            return
        }
        if (UrlParser.isYouTubeBlocked(parsed.platform)) {
            _state.update {
                it.copy(
                    error = "YouTube links are not supported in this build. Get the GitHub " +
                        "release of ClipVault for YouTube support.",
                    errorNeedsCookies = false,
                )
            }
            return
        }
        if (!parsed.platform.isPrimary) {
            val sources = Platform.available.joinToString(", ") { it.displayName }
            _state.update {
                it.copy(
                    error = "ClipVault could not recognise that link. Supported: $sources.",
                    errorNeedsCookies = false,
                )
            }
            return
        }

        fetchJob?.cancel()
        _state.update {
            it.copy(
                input = parsed.url,
                isFetching = true,
                error = null,
                errorNeedsCookies = false,
                metadata = null,
            )
        }

        fetchJob = viewModelScope.launch {
            try {
                val settings = settingsStore.settings.first()
                engine.fetchMetadata(parsed.url, settings)
                    .onSuccess { metadata ->
                        _state.update {
                            it.copy(
                                isFetching = false,
                                metadata = metadata,
                                selectedKind = if (
                                    it.selectedKind == MediaKind.AUDIO &&
                                    !metadata.hasAudioOnlyFormat &&
                                    metadata.platform != com.clipvault.app.data.model.Platform.TIKTOK
                                ) {
                                    MediaKind.VIDEO
                                } else {
                                    it.selectedKind
                                },
                            )
                        }
                    }
                    .onFailure { throwable ->
                        if (throwable is kotlinx.coroutines.CancellationException) throw throwable
                        val userFacing = (throwable as? VideoEngine.EngineException)?.userFacing
                            ?: ErrorMapper.map(throwable, parsed.platform)
                        _state.update {
                            it.copy(
                                isFetching = false,
                                error = userFacing.fullMessage,
                                errorNeedsCookies = userFacing.needsCookies,
                            )
                        }
                    }
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                // A newer fetch superseded this one; the newer request owns the
                // spinner state, so it is intentionally not reset here.
                throw cancellation
            }
        }
    }

    // -----------------------------------------------------------------------
    // Selection
    // -----------------------------------------------------------------------

    fun selectKind(kind: MediaKind) = _state.update {
        it.copy(selectedKind = kind, settingsTouched = true)
    }

    fun selectQuality(quality: VideoQuality) = _state.update {
        it.copy(selectedQuality = quality, settingsTouched = true)
    }

    fun selectAudioFormat(format: AudioFormat) = _state.update {
        it.copy(selectedAudioFormat = format, settingsTouched = true)
    }

    // -----------------------------------------------------------------------
    // Download
    // -----------------------------------------------------------------------

    fun download() {
        val current = _state.value
        val metadata = current.metadata ?: return
        if (activeDownloads.value.any { it.isActive }) {
            _state.update { it.copy(error = ErrorMapper.alreadyRunning().fullMessage) }
            return
        }
        val request = DownloadRequest.fromMetadata(
            metadata = metadata,
            kind = current.selectedKind,
            quality = current.selectedQuality,
            audioFormat = current.selectedAudioFormat,
        )
        DownloadService.start(getApplication(), request)
        _state.update { it.copy(error = null) }
    }

    fun cancelDownload() {
        DownloadService.cancel(getApplication())
    }

    fun dismissResult(itemId: String) {
        ActiveDownloads.remove(itemId)
    }

    fun dismissError() = _state.update { it.copy(error = null, errorNeedsCookies = false) }

    companion object {
        private const val MAX_INPUT = 4_096
    }
}
