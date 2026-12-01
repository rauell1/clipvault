package com.clipvault.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clipvault.app.data.prefs.AppSettings
import com.clipvault.app.engine.UrlParser
import com.clipvault.app.ui.ClipVaultRoot
import com.clipvault.app.ui.theme.ClipVaultTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-activity host.
 *
 * Responsibilities:
 *  - render the Compose tree
 *  - receive ACTION_SEND / ACTION_VIEW share intents and hand the raw text to the UI
 *  - request POST_NOTIFICATIONS on Android 13+
 *  - deep-link straight to the Downloads tab when launched from a share sheet
 */
class MainActivity : ComponentActivity() {

    private val _sharedText = MutableStateFlow<String?>(null)
    val sharedText: StateFlow<String?> = _sharedText.asStateFlow()

    private val _startTab = MutableStateFlow<String?>(null)
    val startTab: StateFlow<String?> = _startTab.asStateFlow()

    private var notificationPermissionRequested = false
    private var pendingClipboardCapture = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            // Non fatal: the foreground service still runs, the notification is
            // only hidden. Settings links to the system notification screen.
            Toast.makeText(
                this,
                getString(R.string.error_notifications),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ClipVaultApp.get().warmUpEngine()

        // Only ask after the first frame is drawn, so the dialog never blocks the UI.
        window.decorView.post { ensureNotificationPermission() }

        handleIntent(intent)

        setContent {
            val settings by ClipVaultApp.get().settingsStore.settings.collectAsStateWithLifecycle(
                initialValue = AppSettings(),
            )
            ClipVaultTheme(themeMode = settings.themeMode) {
                ClipVaultRoot(
                    sharedText = sharedText,
                    startTab = startTab,
                    onSharedTextConsumed = { _sharedText.value = null },
                    onStartTabConsumed = { _startTab.value = null },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // A share received while the activity was already alive.
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingClipboardCapture) {
            readClipboardForQuickCapture()
        }
    }

    private fun readClipboardForQuickCapture() {
        pendingClipboardCapture = false
        val clipboard = getSystemService(android.content.ClipboardManager::class.java)
        val text = runCatching { clipboard?.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
        val parsed = UrlParser.extract(text)
        if (parsed != null) {
            _sharedText.value = parsed.url
            _startTab.value = TAB_DOWNLOAD
        } else {
            Toast.makeText(this, R.string.capture_empty, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Pulls the most useful string out of a share payload.
     *
     * Apps are inconsistent: browsers send EXTRA_TEXT, YouTube Music sends
     * EXTRA_TEXT plus a URL in EXTRA_SUBJECT, some send Spanned HTML, and a few
     * share the media Uri instead. EXTRA_STREAM is a content:// Uri for a local
     * file, which yt-dlp cannot fetch, so it is deliberately *not* used as a
     * download source — only as a last-resort identifier for its display name.
     */
    private fun extractSharedText(intent: Intent): String? {
        val candidates = buildList {
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let(::add)
            intent.getStringExtra(Intent.EXTRA_SUBJECT)?.let(::add)
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::add)
        }
        return candidates.firstOrNull { candidate ->
            // A usable payload must contain something link-shaped.
            UrlParser.extract(candidate) != null
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_QUICK_CAPTURE, false)) {
            _startTab.value = TAB_DOWNLOAD
            intent.removeExtra(EXTRA_QUICK_CAPTURE)
            pendingClipboardCapture = true
            if (hasWindowFocus()) {
                readClipboardForQuickCapture()
            }
            return
        }
        if (intent.getBooleanExtra(EXTRA_SHORTCUT_PASTE, false)) {
            _startTab.value = TAB_DOWNLOAD
            intent.removeExtra(EXTRA_SHORTCUT_PASTE)
            return
        }

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val shared = extractSharedText(intent)
                if (!shared.isNullOrBlank()) {
                    _sharedText.value = shared
                    _startTab.value = TAB_DOWNLOAD
                } else {
                    // Nothing usable: say so instead of opening a blank screen.
                    Toast.makeText(this, R.string.share_no_link, Toast.LENGTH_LONG).show()
                }
                // Do not re-consume the same payload on the next onResume().
                intent.action = ACTION_CONSUMED
            }

            Intent.ACTION_VIEW -> {
                val url = intent.data?.toString()
                if (!url.isNullOrBlank()) {
                    _sharedText.value = url
                    _startTab.value = TAB_DOWNLOAD
                }
                intent.action = ACTION_CONSUMED
            }

            else -> {
                intent.getStringExtra(EXTRA_NAVIGATE_TO)?.let { _startTab.value = it }
            }
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted && !notificationPermissionRequested) {
            notificationPermissionRequested = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        private const val ACTION_CONSUMED = "com.clipvault.app.action.CONSUMED"

        const val EXTRA_SHORTCUT_PASTE = "clipvault.shortcut.paste"
        const val EXTRA_QUICK_CAPTURE = "clipvault.quick.capture"
        const val EXTRA_NAVIGATE_TO = "clipvault.navigate.to"

        const val TAB_DOWNLOAD = "download"
        const val TAB_HISTORY = "history"
        const val TAB_SETTINGS = "settings"
    }
}
