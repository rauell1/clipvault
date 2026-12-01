package com.clipvault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.data.prefs.EngineChannel
import com.clipvault.app.data.prefs.PostDownloadAction
import com.clipvault.app.data.prefs.ThemeMode
import com.clipvault.app.engine.MediaIntents
import com.clipvault.app.ui.components.BannerTone
import com.clipvault.app.ui.components.MessageBanner
import com.clipvault.app.ui.components.SelectablePill
import com.clipvault.app.ui.components.UpdateDialog
import com.clipvault.app.ui.components.UpdateNoticeRow
import com.clipvault.app.ui.components.rippleClickable
import com.clipvault.app.ui.theme.ClipVaultColors
import com.clipvault.app.viewmodel.EngineUpdateState
import com.clipvault.app.viewmodel.InstallState
import com.clipvault.app.viewmodel.SettingsViewModel
import com.clipvault.app.viewmodel.UpdateCheckState

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var repoDraft by remember { mutableStateOf("") }
    var repoEditing by remember { mutableStateOf(false) }
    val settings = state.settings
    // Hoisted: used both inside the scrolling column and by the dialogs below.
    val updates = state.checkState

    LaunchedEffect(Unit) { viewModel.refreshInstallPermission() }

    // The overlay permission and the crash log both change outside the app
    // (Settings toggle, a crash), so re-read them every time the screen resumes.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState(context)
                viewModel.reconcileQuickCapture(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = ClipVaultColors.TextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Everything stays on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextTertiary,
        )

        state.message?.let { message ->
            Spacer(Modifier.height(14.dp))
            MessageBanner(
                message = message,
                tone = BannerTone.Success,
                onDismiss = viewModel::clearMessage,
            )
        }

        // ---------------------------------------------------------- Appearance
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Appearance")
        SettingGroup {
            SettingRow(
                title = "Theme",
                subtitle = "Light is the default; choose dark or follow your device",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        SelectablePill(
                            label = mode.label,
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            leadingIcon = false,
                        )
                    }
                }
            }
        }

        // ---------------------------------------------------------- Downloads
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Downloads")
        SettingGroup {
            SettingRow(
                title = "Default quality",
                subtitle = "720p uses less data and often finishes faster",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(VideoQuality.AUTO, VideoQuality.P1080, VideoQuality.P720).forEach { quality ->
                        SelectablePill(
                            label = quality.label,
                            selected = settings.defaultQuality == quality,
                            onClick = { viewModel.setDefaultQuality(quality) },
                            leadingIcon = false,
                        )
                    }
                }
            }
            Divider()
            SettingRow(
                title = "Audio format",
                subtitle = "Container used for audio-only downloads",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(AudioFormat.M4A, AudioFormat.MP3, AudioFormat.OPUS).forEach { format ->
                        SelectablePill(
                            label = format.label,
                            selected = settings.audioFormat == format,
                            onClick = { viewModel.setAudioFormat(format) },
                            leadingIcon = false,
                        )
                    }
                }
            }
            Divider()
            SettingRow(
                title = "When a download finishes",
                subtitle = "What ClipVault offers right after saving",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PostDownloadAction.entries.forEach { action ->
                        SelectablePill(
                            label = when (action) {
                                PostDownloadAction.OPEN -> "Open"
                                PostDownloadAction.SHARE -> "Share"
                                PostDownloadAction.NONE -> "Off"
                            },
                            selected = settings.postDownloadAction == action,
                            onClick = { viewModel.setPostDownloadAction(action) },
                            leadingIcon = false,
                        )
                    }
                }
            }
            Divider()
            ToggleRow(
                icon = Icons.Rounded.WifiOff,
                title = "Wi-Fi only",
                subtitle = "Block new downloads on mobile data",
                checked = settings.wifiOnly,
                onCheckedChange = viewModel::setWifiOnly,
            )
            Divider()
            SettingRow(
                title = "Rate limit",
                subtitle = if (settings.rateLimitKbps == 0) "Unlimited" else "${settings.rateLimitKbps} KB/s",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1024, 4096, 16384).forEach { kbps ->
                        SelectablePill(
                            label = when {
                                kbps == 0 -> "Off"
                                kbps < 1024 -> "${kbps}K"
                                else -> "${kbps / 1024}M"
                            },
                            selected = settings.rateLimitKbps == kbps,
                            onClick = { viewModel.setRateLimit(kbps) },
                            leadingIcon = false,
                        )
                    }
                }
            }
            Divider()
            SettingRow(
                title = "Save location",
                subtitle = "Movies/ClipVault · Music/ClipVault",
            ) {
                Text(
                    text = "MediaStore",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClipVaultColors.TextTertiary,
                )
            }
        }

        // ------------------------------------------------------ Quick capture
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Quick capture")
        SettingGroup {
            ToggleRow(
                icon = Icons.Rounded.Layers,
                title = "Floating button",
                subtitle = "Copy a link, tap the bubble, download starts. Needs \"Display over other apps\".",
                checked = state.quickCaptureEnabled,
                onCheckedChange = { viewModel.setQuickCaptureEnabled(it, context) },
            )
            if (state.quickCaptureEnabled && !state.overlayPermissionGranted) {
                Divider()
                InlineNotice(
                    text = "Tap the switch again after granting \"Display over other apps\" so the bubble can appear.",
                    tone = BannerTone.Warning,
                    onDismiss = {},
                )
                Divider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .rippleClickable {
                            com.clipvault.app.service.QuickCaptureService.openOverlaySettings(context)
                        }
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Open overlay settings",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClipVaultColors.TextPrimary,
                    )
                    Text(
                        text = "Open ↗",
                        style = MaterialTheme.typography.labelMedium,
                        color = ClipVaultColors.Primary,
                    )
                }
            }
        }

        // ------------------------------------------------------------- Engine
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Media engine")
        SettingGroup {
            SettingRow(
                title = "yt-dlp channel",
                subtitle = "Nightly/master ship fixes faster when a site changes",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngineChannel.entries.forEach { channel ->
                        SelectablePill(
                            label = channel.label,
                            selected = settings.ytdlpChannel == channel,
                            onClick = { viewModel.setEngineChannel(channel) },
                            leadingIcon = false,
                        )
                    }
                }
            }
            Divider()
            SettingRow(
                title = "Bundled engine",
                subtitle = state.engineVersion.take(48),
                leadingIcon = Icons.Rounded.Sync,
            ) {
                MiniAction(
                    label = if (state.engineUpdateState is EngineUpdateState.Working) "Updating…" else "Update",
                    loading = state.engineUpdateState is EngineUpdateState.Working,
                    onClick = viewModel::updateEngine,
                )
            }
            when (val update = state.engineUpdateState) {
                is EngineUpdateState.Done -> {
                    Divider()
                    InlineNotice(
                        text = if (update.alreadyLatest) {
                            "Engine already at the newest build."
                        } else {
                            "Engine updated. Retry any failed download."
                        },
                        tone = BannerTone.Success,
                        onDismiss = viewModel::dismissEngineUpdateState,
                    )
                }
                is EngineUpdateState.Failed -> {
                    Divider()
                    InlineNotice(
                        text = update.message,
                        tone = BannerTone.Error,
                        onDismiss = viewModel::dismissEngineUpdateState,
                    )
                }
                else -> Unit
            }
            Divider()
            ToggleRow(
                icon = Icons.Rounded.Bolt,
                title = "Refresh engine on launch",
                subtitle = "Check for a newer yt-dlp at most every 6 hours",
                checked = settings.updateEngineOnLaunch,
                onCheckedChange = viewModel::setUpdateEngineOnLaunch,
            )
        }

        // ------------------------------------------------------------ Privacy
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Privacy & network")
        SettingGroup {
            SettingRow(
                title = "Cookie import",
                subtitle = if (settings.hasCookies) {
                    "Cookies stored — unlocks private posts"
                } else {
                    "Paste a Netscape cookies.txt for private or age-gated posts"
                },
                leadingIcon = Icons.Rounded.Cookie,
            ) {
                MiniAction(
                    label = if (settings.hasCookies) "Manage" else "Import",
                    onClick = viewModel::openCookieEditor,
                )
            }
            Divider()
            ToggleRow(
                icon = Icons.Rounded.Public,
                title = "Faster downloads (aria2c)",
                subtitle = "Use up to 8 connections; turn off for hosts that work better natively",
                checked = settings.preferAria2,
                onCheckedChange = viewModel::setPreferAria2,
            )
        }

        // ------------------------------------------------------------- Updates
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Updates")
        if (updates is UpdateCheckState.Available) {
            Spacer(Modifier.height(10.dp))
            UpdateNoticeRow(
                release = updates.release,
                currentVersion = updates.currentVersion,
                onOpen = viewModel::checkForAppUpdate,
            )
        }
        Spacer(Modifier.height(10.dp))
        SettingGroup {
            SettingRow(
                title = "Check for updates",
                subtitle = when (updates) {
                    is UpdateCheckState.Checking -> "Contacting GitHub Releases…"
                    is UpdateCheckState.Latest -> "You are on the latest release"
                    is UpdateCheckState.Failed -> updates.message
                    is UpdateCheckState.Available -> "Version ${updates.release.version} is available"
                    else -> "Current version v${state.appVersion}"
                },
                leadingIcon = Icons.Rounded.SystemUpdate,
            ) {
                MiniAction(
                    label = if (updates is UpdateCheckState.Checking) "Checking…" else "Check",
                    loading = updates is UpdateCheckState.Checking,
                    onClick = viewModel::checkForAppUpdate,
                )
            }
            Divider()
            ToggleRow(
                icon = Icons.Rounded.SystemUpdate,
                title = "Check on launch",
                subtitle = "Query GitHub Releases when ClipVault opens",
                checked = settings.autoCheckUpdates,
                onCheckedChange = viewModel::setAutoCheckUpdates,
            )
            Divider()
            SettingRow(
                title = "Release repository",
                subtitle = settings.githubSlug ?: "Set owner/repo to enable self-updates",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!settings.isDefaultGithubRepo) {
                        MiniAction(
                            label = "Reset",
                            onClick = {
                                repoEditing = false
                                viewModel.resetGithubRepo()
                            },
                        )
                    }
                    MiniAction(
                        label = if (repoEditing) "Save" else "Edit",
                        onClick = {
                            if (repoEditing) {
                                if (viewModel.setGithubRepo(repoDraft)) repoEditing = false
                            } else {
                                repoDraft = settings.githubSlug ?: ""
                                repoEditing = true
                            }
                        }
                    )
                }
            }
            if (repoEditing) {
                Divider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ClipVaultColors.SurfaceHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = repoDraft,
                        onValueChange = { repoDraft = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        textStyle = TextStyle(
                            color = ClipVaultColors.TextPrimary,
                            fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                        ),
                        cursorBrush = SolidColor(ClipVaultColors.Primary),
                        decorationBox = { inner ->
                            Box {
                                if (repoDraft.isEmpty()) {
                                    Text(
                                        text = "owner/repo",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ClipVaultColors.TextTertiary,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }
            }
            if (updates is UpdateCheckState.Latest) {
                Divider()
                InlineNotice(
                    text = "ClipVault is up to date (v${updates.currentVersion}).",
                    tone = BannerTone.Success,
                    onDismiss = viewModel::dismissCheckState,
                )
            }
            if (updates is UpdateCheckState.Failed) {
                Divider()
                InlineNotice(
                    text = updates.message,
                    tone = BannerTone.Warning,
                    onDismiss = viewModel::dismissCheckState,
                )
            }
        }

        // --------------------------------------------------------------- About
        // -------------------------------------------------------- Diagnostics
        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "Diagnostics")
        SettingGroup {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .rippleClickable { viewModel.shareDiagnostics(context) }
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share diagnostic log",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClipVaultColors.TextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (state.hasDiagnostics) {
                            "A crash or error was recorded. Share it to help fix it."
                        } else {
                            "No errors recorded. You can still share device details."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.hasDiagnostics) ClipVaultColors.Warning else ClipVaultColors.TextTertiary,
                    )
                }
                Text(
                    text = "Share",
                    style = MaterialTheme.typography.labelMedium,
                    color = ClipVaultColors.Primary,
                )
            }
            if (state.hasDiagnostics) {
                Divider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .rippleClickable { viewModel.clearDiagnostics(context) }
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Clear log",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClipVaultColors.TextPrimary,
                    )
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = ClipVaultColors.TextTertiary,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel(text = "About")
        SettingGroup {
            SettingRow(title = "Version", subtitle = "ClipVault ${state.appVersion}") {
                Text(
                    text = "GPL-3.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = ClipVaultColors.TextTertiary,
                )
            }
            Divider()
            Text(
                text = "ClipVault runs entirely on your device. There is no ClipVault server, no account " +
                    "and no telemetry. Downloads are performed by the bundled yt-dlp/FFmpeg engine, which " +
                    "talks directly to the source website.",
                style = MaterialTheme.typography.bodySmall,
                color = ClipVaultColors.TextSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Divider()
            Text(
                text = "Bundled GPL-3.0 components: yt-dlp, FFmpeg and aria2c (via youtubedl-android). " +
                    "Sources: github.com/yausername/youtubedl-android",
                style = MaterialTheme.typography.bodySmall,
                color = ClipVaultColors.TextTertiary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Divider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .rippleClickable {
                        val url = "https://${state.settings.githubOwner}.github.io/" +
                            state.settings.githubRepo + "/"
                        runCatching { context.startActivity(MediaIntents.openBrowser(context, url)) }
                    }
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Project website",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClipVaultColors.TextPrimary,
                )
                Text(
                    text = "Open ↗",
                    style = MaterialTheme.typography.labelMedium,
                    color = ClipVaultColors.Primary,
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        Text(
            text = "Only download content you own or are licensed to download. " +
                "Respect each platform's terms of service.",
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextTertiary,
        )
        Spacer(Modifier.height(28.dp))
    }

    if (state.cookieEditorOpen) {
        CookieEditorDialog(
            value = state.cookieDraft,
            onValueChange = viewModel::updateCookieDraft,
            onSave = viewModel::saveCookies,
            onClear = viewModel::clearCookies,
            onDismiss = viewModel::closeCookieEditor,
        )
    }

    if (updates is UpdateCheckState.Available) {
        val installState = state.installState
        UpdateDialog(
            release = updates.release,
            currentVersion = updates.currentVersion,
            downloadPercent = (installState as? InstallState.Downloading)?.percent,
            installReady = installState is InstallState.ReadyToInstall,
            failureMessage = (installState as? InstallState.Failed)?.message,
            onDownload = { viewModel.downloadAndInstall(updates.release, context) },
            onInstall = { viewModel.downloadAndInstall(updates.release, context) },
            onOpenReleasePage = {
                runCatching {
                    context.startActivity(
                        MediaIntents.openBrowser(context, updates.release.pageUrl),
                    )
                }
            },
            onDismiss = {
                viewModel.dismissCheckState()
                viewModel.dismissInstallState()
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Small building blocks
// ---------------------------------------------------------------------------

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = ClipVaultColors.TextTertiary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ClipVaultColors.Surface)
            .padding(horizontal = 16.dp),
    ) {
        content()
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = ClipVaultColors.OutlineFaint, thickness = 1.dp)
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = ClipVaultColors.TextTertiary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = ClipVaultColors.TextPrimary,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ClipVaultColors.TextTertiary,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ClipVaultColors.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = ClipVaultColors.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ClipVaultColors.TextTertiary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ClipVaultColors.OnPrimary,
                checkedTrackColor = ClipVaultColors.Primary,
                uncheckedThumbColor = ClipVaultColors.TextSecondary,
                uncheckedTrackColor = ClipVaultColors.SurfaceHigh,
                uncheckedBorderColor = ClipVaultColors.Outline,
            ),
        )
    }
}

@Composable
private fun MiniAction(
    label: String,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ClipVaultColors.PrimarySoft)
            .rippleClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.5.dp,
                color = ClipVaultColors.Primary,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = ClipVaultColors.Primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun InlineNotice(
    text: String,
    tone: BannerTone,
    onDismiss: () -> Unit,
) {
    val color = when (tone) {
        BannerTone.Success -> ClipVaultColors.Success
        BannerTone.Error -> ClipVaultColors.Error
        BannerTone.Warning -> ClipVaultColors.Warning
        BannerTone.Info -> ClipVaultColors.Primary
    }
    val icon = when (tone) {
        BannerTone.Success -> Icons.Rounded.CheckCircle
        BannerTone.Error -> Icons.Rounded.ErrorOutline
        BannerTone.Warning -> Icons.Rounded.ErrorOutline
        BannerTone.Info -> Icons.Rounded.Info
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "Dismiss",
            style = MaterialTheme.typography.labelSmall,
            color = ClipVaultColors.TextTertiary,
            modifier = Modifier.rippleClickable(onDismiss),
        )
    }
}
