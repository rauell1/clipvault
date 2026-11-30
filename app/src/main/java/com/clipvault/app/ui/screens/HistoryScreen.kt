package com.clipvault.app.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.clipvault.app.data.db.DownloadEntity
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.Platform
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.engine.MediaIntents
import com.clipvault.app.ui.components.QuickShareSheet
import com.clipvault.app.ui.components.SectionHeader
import com.clipvault.app.ui.components.SelectablePill
import com.clipvault.app.ui.components.formatBytes
import com.clipvault.app.ui.components.formatRelativeTime
import com.clipvault.app.ui.components.longPressClickable
import com.clipvault.app.ui.components.rippleClickable
import com.clipvault.app.ui.theme.ClipVaultColors
import com.clipvault.app.viewmodel.HistoryViewModel

@Composable
fun HistoryScreen(viewModel: HistoryViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var sheetEntry by remember { mutableStateOf<DownloadEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DownloadEntity?>(null) }

    val filtered = state.filtered

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "History",
                style = MaterialTheme.typography.headlineLarge,
                color = ClipVaultColors.TextPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.entries.size} saved · ${formatBytes(state.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = ClipVaultColors.TextTertiary,
            )
            Spacer(Modifier.height(16.dp))

            // Filter row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelectablePill(
                    label = "All",
                    selected = state.filter == null,
                    onClick = { viewModel.setFilter(null) },
                    leadingIcon = false,
                )
                Platform.available.forEach { platform ->
                    SelectablePill(
                        label = platform.shortName,
                        selected = state.filter == platform.name,
                        onClick = {
                            viewModel.setFilter(if (state.filter == platform.name) null else platform)
                        },
                        leadingIcon = false,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (state.entries.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ClipVaultColors.Surface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = ClipVaultColors.TextTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = ClipVaultColors.TextPrimary,
                            fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(ClipVaultColors.Primary),
                        decorationBox = { inner ->
                            Box {
                                if (state.query.isEmpty()) {
                                    Text(
                                        "Search title, author or link",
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

            Spacer(Modifier.height(16.dp))
        }

        val nothingAtAll = state.entries.isEmpty() && !state.isLoading
        val noMatches = state.entries.isNotEmpty() && filtered.isEmpty()

        if (state.isLoading) {
            EmptyHistory(isLoading = true)
        } else if (nothingAtAll) {
            EmptyHistory(isLoading = false)
        } else if (noMatches) {
            NoMatches()
        } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    SectionHeader(
                        title = if (state.filter == null) "All downloads" else "Filtered",
                        trailing = {
                            Text(
                                text = "Clear all",
                                style = MaterialTheme.typography.labelSmall,
                                color = ClipVaultColors.TextTertiary,
                                modifier = Modifier.rippleClickable { confirmClear = true },
                            )
                        },
                    )
                }
                items(filtered, key = { it.id }) { entry ->
                    HistoryRow(
                        entry = entry,
                        onOpen = {
                            MediaIntents.open(context, entry.fileUri, entry.mimeType)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        },
                        onLongPress = { sheetEntry = entry },
                    )
                }
            }
        }
    }

    QuickShareSheet(
        entry = sheetEntry,
        onDismiss = { sheetEntry = null },
        onDeleteEntry = { entry -> deleteTarget = entry },
        onDeleteFileAndEntry = { entry -> viewModel.deleteFileAndEntry(entry, removeFile = true) },
    )

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = ClipVaultColors.Surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Remove from history?", color = ClipVaultColors.TextPrimary) },
            text = {
                Text(
                    "The entry is removed from ClipVault. The media file already saved in your gallery is not deleted.",
                    color = ClipVaultColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget?.let { viewModel.delete(it) }
                    deleteTarget = null
                }) { Text("Remove", color = ClipVaultColors.Error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = ClipVaultColors.TextTertiary)
                }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = ClipVaultColors.Surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear all history?", color = ClipVaultColors.TextPrimary) },
            text = {
                Text(
                    "All ${state.entries.size} entries will be removed. Files in your gallery stay untouched.",
                    color = ClipVaultColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearHistory()
                    confirmClear = false
                }) { Text("Clear", color = ClipVaultColors.Error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = ClipVaultColors.TextTertiary)
                }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    entry: DownloadEntity,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    val platform = Platform.fromName(entry.platform)
    val isAudio = entry.kind.equals(MediaKind.AUDIO.name, ignoreCase = true)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ClipVaultColors.Surface)
            .longPressClickable(onLongClick = onLongPress, onClick = onOpen)
            .padding(10.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 84.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ClipVaultColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            val thumbnail = entry.thumbnailUrl
            if (thumbnail != null && !isAudio) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(thumbnail)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (isAudio) Icons.Rounded.GraphicEq else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color(platform.brandColor),
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                color = ClipVaultColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = listOfNotNull(
                    platform.shortName,
                    qualityLabel(entry, isAudio),
                    formatBytes(entry.sizeBytes),
                    formatRelativeTime(entry.createdAt),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = ClipVaultColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = ClipVaultColors.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun qualityLabel(entry: DownloadEntity, isAudio: Boolean): String? {
    val raw = entry.quality ?: return null
    if (isAudio) return AudioFormat.fromName(raw).label
    val quality = VideoQuality.fromName(raw)
    return if (quality == VideoQuality.AUTO) "Best" else quality.label
}

@Composable
private fun NoMatches() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = ClipVaultColors.TextTertiary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "No matches",
            style = MaterialTheme.typography.titleMedium,
            color = ClipVaultColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Try another search term or platform filter.",
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextTertiary,
        )
    }
}

@Composable
private fun EmptyHistory(isLoading: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ClipVaultColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = ClipVaultColors.TextTertiary,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = if (isLoading) "Loading…" else "Nothing saved yet",
            style = MaterialTheme.typography.titleMedium,
            color = ClipVaultColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isLoading) "Reading your local history." else
                "Downloads you finish will show up here, with a link back to the original post.",
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextTertiary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
