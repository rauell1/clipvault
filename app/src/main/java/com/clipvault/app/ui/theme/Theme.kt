package com.clipvault.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * ClipVault is dark by design; the palette is deliberately not derived from the
 * system wallpaper so the brand stays consistent on every device.
 */
private val ClipVaultDarkScheme = darkColorScheme(
    primary = ClipVaultColors.Primary,
    onPrimary = ClipVaultColors.OnPrimary,
    primaryContainer = ClipVaultColors.PrimaryDim,
    onPrimaryContainer = Color.White,
    secondary = ClipVaultColors.TextSecondary,
    onSecondary = ClipVaultColors.Background,
    secondaryContainer = ClipVaultColors.SurfaceHigh,
    onSecondaryContainer = ClipVaultColors.TextPrimary,
    tertiary = ClipVaultColors.Success,
    onTertiary = ClipVaultColors.Background,
    background = ClipVaultColors.Background,
    onBackground = ClipVaultColors.TextPrimary,
    surface = ClipVaultColors.Surface,
    onSurface = ClipVaultColors.TextPrimary,
    surfaceVariant = ClipVaultColors.SurfaceHigh,
    onSurfaceVariant = ClipVaultColors.TextSecondary,
    surfaceContainer = ClipVaultColors.Surface,
    surfaceContainerHigh = ClipVaultColors.SurfaceHigh,
    surfaceContainerHighest = ClipVaultColors.SurfaceHighest,
    surfaceContainerLow = ClipVaultColors.Background,
    surfaceContainerLowest = ClipVaultColors.Background,
    outline = ClipVaultColors.Outline,
    outlineVariant = ClipVaultColors.OutlineFaint,
    error = ClipVaultColors.Error,
    onError = ClipVaultColors.Background,
    errorContainer = ClipVaultColors.ErrorSoft,
    onErrorContainer = ClipVaultColors.Error,
    scrim = ClipVaultColors.Scrim,
)

@Composable
fun ClipVaultTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = ClipVaultDarkScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = Color.Transparent.toArgb()
                window.navigationBarColor = Color.Transparent.toArgb()
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ClipVaultTypography,
        content = content,
    )
}
