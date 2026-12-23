package com.clipvault.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.Platform
import com.clipvault.app.engine.MediaIntents
import com.clipvault.app.ui.components.AudioFormatPicker
import com.clipvault.app.ui.components.BannerTone
import com.clipvault.app.ui.components.DownloadBanner
import com.clipvault.app.ui.components.HeadlineTitle
import com.clipvault.app.ui.components.MediaKindToggle
import com.clipvault.app.ui.components.MediaPreviewCard
import com.clipvault.app.ui.components.MessageBanner
import com.clipvault.app.ui.components.PlatformBadge
import com.clipvault.app.ui.components.PlatformChip
import com.clipvault.app.ui.components.QualityPicker
import com.clipvault.app.ui.components.QualitySummary
import com.clipvault.app.ui.components.SectionHeader
import com.clipvault.app.ui.components.rippleClickable
import com.clipvault.app.ui.theme.ClipVaultColors
import com.clipvault.app.viewmodel.DownloadViewModel

@Composable
fun DownloadScreen(viewModel: DownloadViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val banner by viewModel.bannerItem.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Auto-fetch once per shared/pasted link. `input` only changes on paste or
    // edit, so returning to this tab never re-triggers a network call.
    LaunchedEffect(state.input) {
        if (state.input.isNotBlank() && state.metadata == null && !state.isFetching) {
            viewModel.fetch()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))

        HeadlineTitle(
            eyebrow = "CLIPVAULT",
            title = "Paste a link.\nGet the file.",
            subtitle = "X, Instagram, Threads, TikTok, LinkedIn, YouTube and more — saved straight to your gallery.",
        )

        Spacer(Modifier.height(22.dp))

        UrlInputCard(
            value = state.input,
            onValueChange = viewModel::onInputChange,
            platform = state.detectedPlatform,
            isFetching = state.isFetching,
            canFetch = state.canFetch,
            onPaste = {
                val clip = clipboard.getText()?.text?.toString()
                if (clip.isNullOrBlank()) {
                    keyboard?.hide()
                } else {
                    viewModel.pasteFromClipboard(clip)
                }
            },
            onFetch = {
                keyboard?.hide()
                viewModel.fetch()
            },
            onClear = viewModel::clear,
        )

        Spacer(Modifier.height(14.dp))

        SectionHeader(title = "Supported platforms")
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Platform.primary.forEach { platform ->
                PlatformChip(
                    platform = platform,
                    selected = state.detectedPlatform == platform,
                )
            }
        }

        AnimatedVisibility(
            visible = state.error != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Column {
                state.error?.let { message ->
                    Spacer(Modifier.height(16.dp))
                    MessageBanner(
                        message = message,
                        tone = BannerTone.Error,
                        onDismiss = viewModel::dismissError,
                    )
                }
            }
        }

        AnimatedVisibility(visible = banner != null, enter = fadeIn(), exit = fadeOut()) {
            Column {
                Spacer(Modifier.height(16.dp))
                DownloadBanner(
                    item = banner,
                    onCancel = viewModel::cancelDownload,
                    onOpen = { item ->
                        item.savedUri?.let { uri ->
                            val mime = if (item.kind == MediaKind.AUDIO) "audio/*" else "video/*"
                            MediaIntents.open(context, uri, mime)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        }
                    },
                    onShare = { item ->
                        item.savedUri?.let { uri ->
                            val mime = if (item.kind == MediaKind.AUDIO) "audio/*" else "video/*"
                            MediaIntents.share(context, uri, mime, item.title)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        }
                    },
                    onDismiss = viewModel::dismissResult,
                    onRetry = { item ->
                        viewModel.dismissResult(item.id)
                        viewModel.download()
                    },
                )
            }
        }

        if (state.isFetching) {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = ClipVaultColors.Primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Reading post…",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClipVaultColors.TextSecondary,
                )
            }
        }

        AnimatedVisibility(visible = state.metadata != null) {
            Column {
                state.metadata?.let { metadata ->
                    Spacer(Modifier.height(20.dp))
                    MediaPreviewCard(metadata = metadata)

                    Spacer(Modifier.height(18.dp))
                    MediaKindToggle(
                        selected = state.selectedKind,
                        onSelect = viewModel::selectKind,
                    )

                    if (state.selectedKind == MediaKind.VIDEO) {
                        Spacer(Modifier.height(18.dp))
                        QualityPicker(
                            options = state.qualityOptions,
                            selected = state.selectedQuality,
                            onSelect = viewModel::selectQuality,
                        )
                    } else {
                        Spacer(Modifier.height(18.dp))
                        AudioFormatPicker(
                            selected = state.selectedAudioFormat,
                            onSelect = viewModel::selectAudioFormat,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    QualitySummary(
                        kind = state.selectedKind,
                        quality = state.selectedQuality,
                        audioFormat = state.selectedAudioFormat,
                    )

                    Spacer(Modifier.height(18.dp))
                    DownloadButton(
                        kind = state.selectedKind,
                        enabled = state.canDownload,
                        onClick = viewModel::download,
                    )
                }
            }
        }

        if (!state.engineReady) {
            Spacer(Modifier.height(16.dp))
            MessageBanner(
                message = "Warming up the on-device media engine. The first run unpacks Python and " +
                    "FFmpeg, which can take a few seconds.",
                tone = BannerTone.Info,
            )
        }

        Spacer(Modifier.height(28.dp))
        Text(
            text = "Only download content you own or are licensed to download. " +
                "Respect each platform's terms.",
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextTertiary,
        )
        Spacer(Modifier.height(28.dp))
    }
}

// ---------------------------------------------------------------------------
// URL input
// ---------------------------------------------------------------------------

@Composable
private fun UrlInputCard(
    value: String,
    onValueChange: (String) -> Unit,
    platform: Platform,
    isFetching: Boolean,
    canFetch: Boolean,
    onPaste: () -> Unit,
    onFetch: () -> Unit,
    onClear: () -> Unit,
) {
    val hasText = value.isNotBlank()
    val borderColor by animateColorAsState(
        targetValue = if (hasText) ClipVaultColors.Primary.copy(alpha = 0.45f) else ClipVaultColors.Outline,
        animationSpec = tween(220),
        label = "url-border",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ClipVaultColors.Surface)
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
            .padding(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = if (hasText) ClipVaultColors.Primary else ClipVaultColors.TextTertiary,
                modifier = Modifier.size(18.dp),
            )

            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = "Paste a video link…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClipVaultColors.TextTertiary,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(
                        color = ClipVaultColors.TextPrimary,
                        fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                    ),
                    cursorBrush = SolidColor(ClipVaultColors.Primary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onFetch() }),
                )
            }

            if (hasText) {
                TextButton(
                    onClick = onClear,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(
                        text = "Clear",
                        color = ClipVaultColors.TextTertiary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        if (hasText) {
            Spacer(Modifier.height(10.dp))
            PlatformBadge(platform = platform, size = 22, showName = true)
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryAction(
                label = "Paste",
                icon = Icons.Rounded.ContentPaste,
                onClick = onPaste,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onFetch,
                enabled = canFetch,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ClipVaultColors.Primary,
                    contentColor = ClipVaultColors.OnPrimary,
                    disabledContainerColor = ClipVaultColors.SurfaceHigh,
                    disabledContentColor = ClipVaultColors.TextTertiary,
                ),
                contentPadding = PaddingValues(vertical = 12.dp),
            ) {
                if (isFetching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ClipVaultColors.OnPrimary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Fetch", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SecondaryAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ClipVaultColors.SurfaceHigh)
            .rippleClickable(onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ClipVaultColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = ClipVaultColors.TextSecondary)
    }
}

@Composable
private fun DownloadButton(
    kind: MediaKind,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = ClipVaultColors.Primary,
            contentColor = ClipVaultColors.OnPrimary,
            disabledContainerColor = ClipVaultColors.SurfaceHigh,
            disabledContentColor = ClipVaultColors.TextTertiary,
        ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (kind == MediaKind.AUDIO) "Download audio" else "Download video",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "to Gallery",
            style = MaterialTheme.typography.labelMedium,
            color = ClipVaultColors.OnPrimary.copy(alpha = 0.72f),
        )
    }
}
