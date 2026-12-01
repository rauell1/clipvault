package com.clipvault.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.clipvault.app.data.prefs.ThemeMode

@Composable
fun ClipVaultTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (darkTheme) ClipVaultDarkPalette else ClipVaultLightPalette
    val colorScheme = palette.colorScheme(darkTheme)
    val view = LocalView.current

    CompositionLocalProvider(LocalClipVaultPalette provides palette) {
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                @Suppress("DEPRECATION")
                run {
                    window.statusBarColor = Color.Transparent.toArgb()
                    window.navigationBarColor = Color.Transparent.toArgb()
                }
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }

        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClipVaultTypography,
            content = content,
        )
    }
}

private fun ClipVaultPalette.colorScheme(darkTheme: Boolean): ColorScheme =
    if (darkTheme) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryDim,
            onPrimaryContainer = onPrimary,
            secondary = textSecondary,
            onSecondary = background,
            secondaryContainer = surfaceHigh,
            onSecondaryContainer = textPrimary,
            tertiary = success,
            onTertiary = background,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textSecondary,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            surfaceContainerLow = background,
            surfaceContainerLowest = background,
            outline = outline,
            outlineVariant = outlineFaint,
            error = error,
            onError = background,
            errorContainer = errorSoft,
            onErrorContainer = error,
            scrim = scrim,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryDim,
            onPrimaryContainer = onPrimary,
            secondary = textSecondary,
            onSecondary = background,
            secondaryContainer = surfaceHigh,
            onSecondaryContainer = textPrimary,
            tertiary = success,
            onTertiary = background,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textSecondary,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            surfaceContainerLow = background,
            surfaceContainerLowest = background,
            outline = outline,
            outlineVariant = outlineFaint,
            error = error,
            onError = background,
            errorContainer = errorSoft,
            onErrorContainer = error,
            scrim = scrim,
        )
    }
