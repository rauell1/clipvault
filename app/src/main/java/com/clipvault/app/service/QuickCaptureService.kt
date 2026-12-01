package com.clipvault.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.clipvault.app.MainActivity
import com.clipvault.app.R
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.DownloadRequest
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.data.prefs.SettingsStore
import com.clipvault.app.engine.UrlParser
import com.clipvault.app.ui.theme.ClipVaultColors
import com.clipvault.app.ui.theme.ClipVaultTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The "draw over other apps" quick-capture bubble.
 *
 * Why this exists: the slow part of saving a clip is not the download, it is the
 * five taps through another app to get back to ClipVault. With this running the
 * flow is *copy the link, tap the bubble* — the service reads the clipboard,
 * builds a request from the user's default settings and starts DownloadService
 * without ever bringing ClipVault to the foreground.
 *
 * The bubble is deliberately tiny and draggable, and lives in a foreground
 * service with a low-importance notification so Android does not kill it.
 *
 * Requires SYSTEM_ALERT_WINDOW, which is **not** grantable at runtime: the user
 * flips it in Settings, which [canDrawOverlays] reports on. The app never
 * requests it silently; the Settings switch explains and deep-links.
 */
class QuickCaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsStore by lazy { SettingsStore(applicationContext) }

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlays(this)) {
            // Permission was revoked while the service was alive.
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        startAsForeground()
        addBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                runCatching { settingsStore.setQuickCaptureEnabled(false) }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (!canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        bubbleView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        bubbleView = null
        scope.cancel()
        super.onDestroy()
    }

    // -----------------------------------------------------------------------
    // Foreground notification
    // -----------------------------------------------------------------------

    private fun startAsForeground() {
        ensureChannel()
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, QuickCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(getString(R.string.capture_channel_name))
            .setContentText(getString(R.string.capture_hint))
            .setContentIntent(open)
            .addAction(0, "Turn off", stop)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_CAPTURE,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID_CAPTURE, notification)
        }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_CAPTURE) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CAPTURE,
                getString(R.string.capture_channel_name),
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = getString(R.string.capture_channel_description)
                setShowBadge(false)
                setSound(null, null)
            },
        )
    }

    // -----------------------------------------------------------------------
    // The bubble
    // -----------------------------------------------------------------------

    private fun addBubble() {
        val manager = windowManager ?: return
        val sizePx = (56 * resources.displayMetrics.density).toInt()

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - sizePx - (12 * resources.displayMetrics.density).toInt()
            y = resources.displayMetrics.heightPixels / 3
        }

        val root = ComposeView(this).apply {
            setContent {
                ClipVaultTheme {
                    CaptureBubble(onClick = { captureFromClipboard() })
                }
            }
        }
        val container = FrameLayout(this).apply { addView(root) }
        container.setOnTouchListener(DragTouchListener(params, sizePx))

        runCatching { manager.addView(container, params) }
            .onFailure { Log.e(TAG, "Could not add the capture bubble", it) }

        bubbleView = container
        layoutParams = params
    }

    /** Drag to move, tap to capture. */
    private inner class DragTouchListener(
        private val params: WindowManager.LayoutParams,
        private val sizePx: Int,
    ) : View.OnTouchListener {
        private var initialX = 0
        private var initialY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var moved = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > TAP_SLOP_PX || kotlin.math.abs(dy) > TAP_SLOP_PX) {
                        moved = true
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { windowManager?.updateViewLayout(bubbleView, params) }
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) view.performClick()
                    return true
                }
            }
            return false
        }
    }

    // -----------------------------------------------------------------------
    // Capture
    // -----------------------------------------------------------------------

    private fun captureFromClipboard() {
        // Android 10+ restricts clipboard reads to the focused app. Bring
        // MainActivity to focus so it can read the clipboard reliably.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val intent = Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_QUICK_CAPTURE, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(intent) }
                .onFailure {
                    Log.w(TAG, "Could not launch MainActivity for clipboard capture", it)
                    notifyCaptureFailed()
                }
            return
        }

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = runCatching { clipboard?.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
        val parsed = UrlParser.extract(text)

        if (parsed == null) {
            notifyCaptureFailed()
            return
        }

        scope.launch {
            val settings = runCatching { settingsStore.settings.first() }.getOrNull()
            val request = DownloadRequest(
                url = parsed.url,
                platform = parsed.platform.name,
                // yt-dlp will discover the real title; this is only the label
                // shown until it does.
                title = parsed.platform.displayName,
                // Quick capture always grabs the default video quality; the
                // audio-only choice needs a deliberate decision, which the full
                // screen provides.
                kind = MediaKind.VIDEO,
                quality = settings?.defaultQuality ?: VideoQuality.AUTO,
                audioFormat = settings?.audioFormat ?: AudioFormat.M4A,
            )
            DownloadService.start(this@QuickCaptureService, request)
            notifyCaptureStarted()
        }
    }

    private fun notifyCaptureStarted() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(this, CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("Link captured")
            .setContentText("ClipVault started the download.")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID_CAPTURE_RESULT, notification)
    }

    private fun notifyCaptureFailed() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(this, CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(getString(R.string.capture_empty))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID_CAPTURE_RESULT, notification)
    }

    companion object {
        private const val TAG = "QuickCaptureService"
        const val CHANNEL_CAPTURE = "capture"
        const val NOTIFICATION_ID_CAPTURE = 7005
        const val NOTIFICATION_ID_CAPTURE_RESULT = 7006
        const val ACTION_STOP = "com.clipvault.app.action.STOP_CAPTURE"
        private const val TAP_SLOP_PX = 12

        /** Overlay permission is a Settings toggle, not a runtime grant. */
        fun canDrawOverlays(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

        fun start(context: Context) {
            if (!canDrawOverlays(context)) return
            val intent = Intent(context, QuickCaptureService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, QuickCaptureService::class.java))
        }

        /** Deep link to the per-app "Display over other apps" screen. */
        fun openOverlaySettings(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}

/** The floating button itself. Small, round, always legible on any background. */
@Composable
private fun CaptureBubble(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = ClipVaultColors.Primary,
        shadowElevation = 8.dp,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier.size(56.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = "Grab copied link",
                tint = ClipVaultColors.OnPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
