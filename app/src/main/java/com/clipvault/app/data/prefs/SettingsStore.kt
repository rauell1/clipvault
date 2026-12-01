package com.clipvault.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.longPreferencesKey
import com.clipvault.app.BuildConfig
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.VideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Post-download behaviour for the share sheet. */
enum class PostDownloadAction(val label: String) {
    OPEN("Open the file"),
    SHARE("Share the file"),
    NONE("Do nothing"),
    ;

    companion object {
        fun fromName(name: String?): PostDownloadAction =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OPEN
    }
}

/** yt-dlp release channel used by "Update engine". */
enum class EngineChannel(val prefValue: String, val label: String) {
    STABLE("stable", "Stable"),
    NIGHTLY("nightly", "Nightly"),
    MASTER("master", "Master"),
    ;

    companion object {
        fun fromPref(value: String?): EngineChannel =
            entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: STABLE
    }
}

/** Visual appearance used by the app. */
enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System"),
    ;

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: LIGHT
    }
}

/** Everything ClipVault persists, as one snapshot the UI can render directly. */
data class AppSettings(
    val defaultQuality: VideoQuality = VideoQuality.AUTO,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val wifiOnly: Boolean = false,
    val preferAria2: Boolean = true,
    val rateLimitKbps: Int = 0,
    val ytdlpChannel: EngineChannel = EngineChannel.STABLE,
    val autoCheckUpdates: Boolean = true,
    val postDownloadAction: PostDownloadAction = PostDownloadAction.OPEN,
    val githubOwner: String = BuildConfig.GITHUB_OWNER,
    val githubRepo: String = BuildConfig.GITHUB_REPO,
    val hasCookies: Boolean = false,
    val onboarded: Boolean = false,
    val updateEngineOnLaunch: Boolean = false,
    /** Floating "grab copied link" bubble; needs SYSTEM_ALERT_WINDOW. */
    val quickCaptureEnabled: Boolean = false,
    val lastEngineUpdateCheckEpochMs: Long = 0L,
) {
    /** `owner/repo` if usable, otherwise null (self-update disabled). */
    val githubSlug: String?
        get() {
            val owner = githubOwner.trim()
            val repo = githubRepo.trim()
            if (owner.isEmpty() || repo.isEmpty()) return null
            if (owner.equals("YOUR_GITHUB_USERNAME", ignoreCase = true)) return null
            return "$owner/$repo"
        }

    val isDefaultGithubRepo: Boolean
        get() = githubOwner.equals(BuildConfig.GITHUB_OWNER, ignoreCase = true) &&
            githubRepo.equals(BuildConfig.GITHUB_REPO, ignoreCase = true)
}

/**
 * DataStore-backed settings. Every write is a single transaction on the
 * preferences store; the settings screen simply collects [settings].
 */
class SettingsStore(private val context: Context) {

    private val store: DataStore<Preferences> by lazy { context.applicationContext.prefsDataStore }

    val settings: Flow<AppSettings> = store.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { prefs -> prefs.toSettings() }

    suspend fun setDefaultQuality(quality: VideoQuality) = put { it[KEY_DEFAULT_QUALITY] = quality.name }

    suspend fun setAudioFormat(format: AudioFormat) = put { it[KEY_AUDIO_FORMAT] = format.name }

    suspend fun setThemeMode(mode: ThemeMode) = put { it[KEY_THEME_MODE] = mode.name }

    suspend fun setWifiOnly(enabled: Boolean) = put { it[KEY_WIFI_ONLY] = enabled }

    suspend fun setQuickCaptureEnabled(enabled: Boolean) =
        put { it[KEY_QUICK_CAPTURE] = enabled }

    suspend fun setPreferAria2(enabled: Boolean) = put { it[KEY_PREFER_ARIA2] = enabled }

    suspend fun setRateLimit(kbps: Int) = put { it[KEY_RATE_LIMIT] = kbps.coerceIn(0, 1_000_000) }

    suspend fun setEngineChannel(channel: EngineChannel) = put { it[KEY_ENGINE_CHANNEL] = channel.prefValue }

    suspend fun setAutoCheckUpdates(enabled: Boolean) = put { it[KEY_AUTO_CHECK_UPDATES] = enabled }

    suspend fun setPostDownloadAction(action: PostDownloadAction) =
        put { it[KEY_POST_DOWNLOAD_ACTION] = action.name }

    suspend fun setGithubRepo(slug: String) {
        val owner = slug.substringBefore('/', "").trim()
        val repo = slug.substringAfter('/', "").trim()
        put {
            it[KEY_GITHUB_OWNER] = owner
            it[KEY_GITHUB_REPO] = repo
        }
    }

    suspend fun resetGithubRepo() = put {
        it.remove(KEY_GITHUB_OWNER)
        it.remove(KEY_GITHUB_REPO)
    }

    suspend fun setCookies(content: String?) {
        val trimmed = content?.trim().orEmpty()
        put {
            if (trimmed.isEmpty()) {
                it.remove(KEY_COOKIES)
            } else {
                val normalized = if (trimmed.startsWith("# Netscape")) {
                    trimmed
                } else {
                    NESTSCAPE_HEADER + "\n" + trimmed
                }
                it[KEY_COOKIES] = normalized
            }
        }
        // Mirror to the file yt-dlp reads so both stay in sync.
        if (trimmed.isEmpty()) {
            com.clipvault.app.data.prefs.CookieStore.clear(context)
        } else {
            val stored = store.data.first()[KEY_COOKIES]
            if (!stored.isNullOrBlank()) com.clipvault.app.data.prefs.CookieStore.write(context, stored)
        }
    }

    suspend fun clearCookies() {
        put { it.remove(KEY_COOKIES) }
        com.clipvault.app.data.prefs.CookieStore.clear(context)
    }

    suspend fun setOnboarded(value: Boolean = true) = put { it[KEY_ONBOARDED] = value }

    suspend fun setUpdateEngineOnLaunch(enabled: Boolean) = put { it[KEY_UPDATE_ENGINE_ON_LAUNCH] = enabled }

    suspend fun markEngineUpdateCheck(epochMs: Long = System.currentTimeMillis()) =
        put { it[KEY_LAST_ENGINE_UPDATE_CHECK] = epochMs }

    private suspend fun put(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit { prefs -> block(prefs) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val owner = this[KEY_GITHUB_OWNER]?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_OWNER
        val repo = this[KEY_GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_REPO
        val cookies = this[KEY_COOKIES]
        return AppSettings(
            defaultQuality = VideoQuality.fromName(this[KEY_DEFAULT_QUALITY]),
            audioFormat = AudioFormat.fromName(this[KEY_AUDIO_FORMAT]),
            themeMode = ThemeMode.fromName(this[KEY_THEME_MODE]),
            wifiOnly = this[KEY_WIFI_ONLY] ?: false,
            quickCaptureEnabled = this[KEY_QUICK_CAPTURE] ?: false,
            preferAria2 = this[KEY_PREFER_ARIA2] ?: true,
            rateLimitKbps = this[KEY_RATE_LIMIT] ?: 0,
            ytdlpChannel = EngineChannel.fromPref(this[KEY_ENGINE_CHANNEL]),
            autoCheckUpdates = this[KEY_AUTO_CHECK_UPDATES] ?: true,
            postDownloadAction = runCatching {
                PostDownloadAction.valueOf(this[KEY_POST_DOWNLOAD_ACTION] ?: PostDownloadAction.OPEN.name)
            }.getOrDefault(PostDownloadAction.OPEN),
            githubOwner = owner,
            githubRepo = repo,
            hasCookies = !cookies.isNullOrBlank(),
            onboarded = this[KEY_ONBOARDED] ?: false,
            updateEngineOnLaunch = this[KEY_UPDATE_ENGINE_ON_LAUNCH] ?: false,
            lastEngineUpdateCheckEpochMs = this[KEY_LAST_ENGINE_UPDATE_CHECK] ?: 0L,
        )
    }

    companion object {
        private val KEY_DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        private val KEY_AUDIO_FORMAT = stringPreferencesKey("audio_format")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only")
        private val KEY_QUICK_CAPTURE = booleanPreferencesKey("quick_capture")
        private val KEY_PREFER_ARIA2 = booleanPreferencesKey("prefer_aria2")
        private val KEY_RATE_LIMIT = intPreferencesKey("rate_limit_kbps")
        private val KEY_ENGINE_CHANNEL = stringPreferencesKey("engine_channel")
        private val KEY_AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        private val KEY_POST_DOWNLOAD_ACTION = stringPreferencesKey("post_download_action")
        private val KEY_GITHUB_OWNER = stringPreferencesKey("github_owner")
        private val KEY_GITHUB_REPO = stringPreferencesKey("github_repo")
        private val KEY_COOKIES = stringPreferencesKey("cookies_netscape")
        private val KEY_ONBOARDED = booleanPreferencesKey("onboarded")
        private val KEY_UPDATE_ENGINE_ON_LAUNCH = booleanPreferencesKey("update_engine_on_launch")
        private val KEY_LAST_ENGINE_UPDATE_CHECK = longPreferencesKey("last_engine_update_check")

        /** Every Netscape cookie file must start with this line. */
        const val NESTSCAPE_HEADER = "# Netscape HTTP Cookie File"
    }
}

private val Context.prefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "clipvault_settings")
