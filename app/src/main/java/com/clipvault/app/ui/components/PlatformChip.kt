package com.clipvault.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clipvault.app.data.model.Platform
import com.clipvault.app.ui.theme.ClipVaultColors

/**
 * Renders the platform mark as a typographic glyph so ClipVault ships zero
 * third-party brand image files while still being instantly recognisable.
 */
@Composable
fun PlatformBadge(
    platform: Platform,
    modifier: Modifier = Modifier,
    size: Int = 40,
    showName: Boolean = false,
) {
    val brand = Color(platform.brandColor)
    val label = when (platform) {
        Platform.X -> "𝕏"
        Platform.INSTAGRAM -> "IG"
        Platform.THREADS -> "@"
        Platform.TIKTOK -> "♪"
        Platform.LINKEDIN -> "in"
        Platform.YOUTUBE -> "▶"
        Platform.OTHER -> "⛓"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(size.dp / 3))
                .background(brand.copy(alpha = 0.14f))
                .border(1.dp, brand.copy(alpha = 0.28f), RoundedCornerShape(size.dp / 3)),
        ) {
            Text(
                text = label,
                color = brand,
                fontWeight = FontWeight.Bold,
                fontSize = (size * 0.42f).sp,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (showName) {
            Text(
                text = platform.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = ClipVaultColors.TextPrimary,
            )
        }
    }
}

@Composable
fun PlatformChip(
    platform: Platform,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val brand = Color(platform.brandColor)
    val background = if (selected) brand.copy(alpha = 0.18f) else ClipVaultColors.SurfaceHigh
    val borderColor = if (selected) brand.copy(alpha = 0.45f) else ClipVaultColors.Outline

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickableNoRipple(onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        val label = when (platform) {
            Platform.X -> "𝕏"
            Platform.INSTAGRAM -> "IG"
            Platform.THREADS -> "@"
            Platform.TIKTOK -> "♪"
            Platform.LINKEDIN -> "in"
            Platform.YOUTUBE -> "▶"
            Platform.OTHER -> "Link"
        }
        Text(
            text = label,
            color = brand,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = platform.shortName,
            color = if (selected) ClipVaultColors.TextPrimary else ClipVaultColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
