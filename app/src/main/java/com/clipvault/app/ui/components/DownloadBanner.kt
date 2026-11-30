package com.clipvault.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.service.ActiveDownloads
import com.clipvault.app.ui.theme.ClipVaultColors

/**
 * Live card mirroring whatever the DownloadService is doing:
 * queued -> downloading (progress + ETA) -> saving -> saved / failed / cancelled.
 */
@Composable
fun DownloadBanner(
    item: ActiveDownloads.Item?,
    onCancel: () -> Unit,
    onOpen: (ActiveDownloads.Item) -> Unit,
    onShare: (ActiveDownloads.Item) -> Unit,
    onDismiss: (String) -> Unit,
    onRetry: (ActiveDownloads.Item) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = item != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        val current = item ?: return@AnimatedVisibility
        val borderColor = when (current.stage) {
            ActiveDownloads.Stage.FAILED -> ClipVaultColors.Error.copy(alpha = 0.35f)
            ActiveDownloads.Stage.COMPLETED -> ClipVaultColors.Success.copy(alpha = 0.30f)
            else -> ClipVaultColors.OutlineFaint
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ClipVaultColors.Surface,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformBadge(platform = current.platform, size = 34)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp),
                    ) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = ClipVaultColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = statusLine(current),
                            style = MaterialTheme.typography.bodySmall,
                            color = when (current.stage) {
                                ActiveDownloads.Stage.FAILED -> ClipVaultColors.Error
                                ActiveDownloads.Stage.COMPLETED -> ClipVaultColors.Success
                                else -> ClipVaultColors.TextSecondary
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (current.isActive) {
                        BannerAction(
                            icon = Icons.Rounded.Cancel,
                            contentDescription = "Cancel download",
                            onClick = onCancel,
                        )
                    } else {
                        BannerAction(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            onClick = { onDismiss(current.id) },
                        )
                    }
                }

                if (current.isActive) {
                    Spacer(Modifier.height(12.dp))
                    VaultProgressBar(progress = current.progress)
                }

                if (current.stage == ActiveDownloads.Stage.COMPLETED) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BannerPill(
                            icon = Icons.Rounded.OpenInNew,
                            label = "Open",
                            onClick = { onOpen(current) },
                        )
                        BannerPill(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            onClick = { onShare(current) },
                        )
                    }
                }

                if (current.stage == ActiveDownloads.Stage.FAILED) {
                    Spacer(Modifier.height(10.dp))
                    current.message?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClipVaultColors.TextSecondary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    BannerPill(
                        icon = Icons.Rounded.ErrorOutline,
                        label = "Retry",
                        onClick = { onRetry(current) },
                    )
                }
            }
        }
    }
}

private fun statusLine(item: ActiveDownloads.Item): String = when (item.stage) {
    ActiveDownloads.Stage.QUEUED -> "Queued…"
    ActiveDownloads.Stage.DOWNLOADING -> buildString {
        append(if (item.kind == MediaKind.AUDIO) "Audio" else "Video")
        append(" · ")
        append(if (item.progress > 0) "${item.progress}%" else "Connecting…")
        if (item.etaSeconds > 0) append(" · ${formatEtaShort(item.etaSeconds)} left")
    }
    ActiveDownloads.Stage.PROCESSING -> "Merging streams…"
    ActiveDownloads.Stage.SAVING -> "Saving to gallery…"
    ActiveDownloads.Stage.COMPLETED -> "Saved · ${formatBytes(item.savedSizeBytes)}"
    ActiveDownloads.Stage.FAILED -> item.message?.lineSequence()?.firstOrNull() ?: "Download failed"
    ActiveDownloads.Stage.CANCELLED -> "Cancelled"
}

private fun formatEtaShort(seconds: Long): String {
    if (seconds <= 0) return ""
    val minutes = seconds / 60
    return if (minutes > 0) "${minutes}m" else "${seconds}s"
}

@Composable
private fun BannerAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(50))
            .background(ClipVaultColors.SurfaceHigh)
            .rippleClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ClipVaultColors.TextSecondary,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun BannerPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ClipVaultColors.SurfaceHigh)
            .rippleClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ClipVaultColors.Primary, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = ClipVaultColors.TextPrimary)
    }
}

@Composable
fun SavedConfirmationPill(onOpen: () -> Unit, label: String = "Saved to gallery") {
    Surface(
        shape = RoundedCornerShape(50),
        color = ClipVaultColors.SuccessSoft,
        modifier = Modifier.rippleClickable(onOpen),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = ClipVaultColors.Success,
                modifier = Modifier.size(13.dp),
            )
            Text(label, style = MaterialTheme.typography.labelSmall, color = ClipVaultColors.Success)
        }
    }
}
