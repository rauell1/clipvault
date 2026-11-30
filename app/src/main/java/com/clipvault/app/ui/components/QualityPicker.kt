package com.clipvault.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clipvault.app.data.model.AudioFormat
import com.clipvault.app.data.model.MediaKind
import com.clipvault.app.data.model.VideoQuality
import com.clipvault.app.ui.theme.ClipVaultColors

/** Video / Audio segmented switch. */
@Composable
fun MediaKindToggle(
    selected: MediaKind,
    onSelect: (MediaKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ClipVaultColors.SurfaceHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SegmentedButton(
            label = "Video",
            icon = Icons.Rounded.Movie,
            selected = selected == MediaKind.VIDEO,
            onClick = { onSelect(MediaKind.VIDEO) },
            modifier = Modifier.weight(1f),
        )
        SegmentedButton(
            label = "Audio only",
            icon = Icons.Rounded.GraphicEq,
            selected = selected == MediaKind.AUDIO,
            onClick = { onSelect(MediaKind.AUDIO) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SegmentedButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        targetValue = if (selected) ClipVaultColors.Primary else Color.Transparent,
        animationSpec = tween(200),
        label = "segment-bg",
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .rippleClickable(onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) ClipVaultColors.OnPrimary else ClipVaultColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ClipVaultColors.OnPrimary else ClipVaultColors.TextSecondary,
        )
    }
}

/** Horizontal row of quality pills, limited to what the source actually offers. */
@Composable
fun QualityPicker(
    options: List<VideoQuality>,
    selected: VideoQuality,
    onSelect: (VideoQuality) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = "Quality")
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { quality ->
                SelectablePill(
                    label = quality.label,
                    selected = quality == selected,
                    onClick = { onSelect(quality) },
                )
            }
        }
    }
}

/** Audio container picker (M4A / MP3 / OPUS / ...). */
@Composable
fun AudioFormatPicker(
    selected: AudioFormat,
    onSelect: (AudioFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = "Audio format")
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioFormat.entries.forEach { format ->
                SelectablePill(
                    label = format.label,
                    selected = format == selected,
                    onClick = { onSelect(format) },
                )
            }
        }
    }
}

@Composable
fun SelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: Boolean = true,
) {
    val background by animateColorAsState(
        targetValue = if (selected) ClipVaultColors.PrimarySoft else ClipVaultColors.SurfaceHigh,
        animationSpec = tween(180),
        label = "pill-bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) ClipVaultColors.Primary else ClipVaultColors.Outline,
        animationSpec = tween(180),
        label = "pill-border",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .rippleClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected && leadingIcon) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = ClipVaultColors.Primary,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ClipVaultColors.TextPrimary else ClipVaultColors.TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/** Compact "Best available" summary line used below the pickers. */
@Composable
fun QualitySummary(
    kind: MediaKind,
    quality: VideoQuality,
    audioFormat: AudioFormat,
    modifier: Modifier = Modifier,
) {
    val text = when (kind) {
        MediaKind.VIDEO -> if (quality == VideoQuality.AUTO) {
            "Best available video, merged to MP4"
        } else {
            "${quality.label} MP4 · best audio merged"
        }
        MediaKind.AUDIO -> "${audioFormat.label} audio · best available bitrate"
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.HighQuality,
            contentDescription = null,
            tint = ClipVaultColors.TextTertiary,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = ClipVaultColors.TextTertiary,
        )
    }
}
