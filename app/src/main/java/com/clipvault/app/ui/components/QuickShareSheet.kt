package com.clipvault.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clipvault.app.data.db.DownloadEntity
import com.clipvault.app.data.model.Platform
import com.clipvault.app.engine.MediaIntents
import com.clipvault.app.ui.theme.ClipVaultColors

/** Long-press action sheet for a history entry. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickShareSheet(
    entry: DownloadEntity?,
    onDismiss: () -> Unit,
    onDeleteEntry: (DownloadEntity) -> Unit,
    onDeleteFileAndEntry: (DownloadEntity) -> Unit,
) {
    if (entry == null) return
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val platform = Platform.fromName(entry.platform)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ClipVaultColors.Surface,
        contentColor = ClipVaultColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ClipVaultColors.Outline),
                ) {}
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlatformBadge(platform = platform, size = 40)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatBytes(entry.sizeBytes)} · ${formatRelativeTime(entry.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ClipVaultColors.TextTertiary,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            SheetAction(
                icon = Icons.Rounded.OpenInNew,
                label = "Open media",
                onClick = {
                    MediaIntents.open(context, entry.fileUri, entry.mimeType)?.let {
                        runCatching { context.startActivity(it) }
                    }
                    onDismiss()
                },
            )
            SheetAction(
                icon = Icons.Rounded.Share,
                label = "Share file",
                onClick = {
                    MediaIntents.share(context, entry.fileUri, entry.mimeType, entry.title)?.let {
                        runCatching { context.startActivity(it) }
                    }
                    onDismiss()
                },
            )
            SheetAction(
                icon = Icons.Rounded.OpenInBrowser,
                label = "Open original post",
                onClick = {
                    runCatching { context.startActivity(MediaIntents.openBrowser(context, entry.sourceUrl)) }
                    onDismiss()
                },
            )
            SheetAction(
                icon = Icons.Rounded.ContentCopy,
                label = "Copy link",
                onClick = {
                    copyToClipboard(context, entry.sourceUrl)
                    onDismiss()
                },
            )
            Spacer(Modifier.height(8.dp))
            SheetAction(
                icon = Icons.Rounded.DeleteOutline,
                label = "Remove from history",
                tint = ClipVaultColors.Warning,
                onClick = {
                    onDeleteEntry(entry)
                    onDismiss()
                },
            )
            SheetAction(
                icon = Icons.Rounded.DeleteOutline,
                label = "Delete file from device",
                tint = ClipVaultColors.Error,
                onClick = {
                    onDeleteFileAndEntry(entry)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color = ClipVaultColors.TextPrimary,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .rippleClickable(onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
        )
    }
}

fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("ClipVault", text))
}
