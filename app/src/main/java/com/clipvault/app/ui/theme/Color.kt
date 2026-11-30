package com.clipvault.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal data class ClipVaultPalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val outlineFaint: Color,
    val primary: Color,
    val primaryDim: Color,
    val primarySoft: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val error: Color,
    val errorSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val scrim: Color,
)

internal val ClipVaultDarkPalette = ClipVaultPalette(
    background = Color(0xFF09090B),
    surface = Color(0xFF141418),
    surfaceHigh = Color(0xFF1C1C22),
    surfaceHighest = Color(0xFF232329),
    outline = Color(0xFF2A2A33),
    outlineFaint = Color(0xFF1E1E25),
    primary = Color(0xFF6C5CFF),
    primaryDim = Color(0xFF4B3FD1),
    primarySoft = Color(0x336C5CFF),
    onPrimary = Color.White,
    textPrimary = Color(0xFFF2F2F7),
    textSecondary = Color(0xFF9A9AA8),
    textTertiary = Color(0xFF6B6B78),
    error = Color(0xFFFF6B6B),
    errorSoft = Color(0x33FF6B6B),
    success = Color(0xFF4ADE80),
    successSoft = Color(0x334ADE80),
    warning = Color(0xFFFBBF24),
    scrim = Color(0xB3000000),
)

internal val ClipVaultLightPalette = ClipVaultPalette(
    background = Color(0xFFF7F7FA),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFF0EFF5),
    surfaceHighest = Color(0xFFE7E5EF),
    outline = Color(0xFFD4D2DE),
    outlineFaint = Color(0xFFE8E6EF),
    primary = Color(0xFF5B4AE8),
    primaryDim = Color(0xFF4939C7),
    primarySoft = Color(0x225B4AE8),
    onPrimary = Color.White,
    textPrimary = Color(0xFF191821),
    textSecondary = Color(0xFF555460),
    textTertiary = Color(0xFF73727F),
    error = Color(0xFFB3261E),
    errorSoft = Color(0x22B3261E),
    success = Color(0xFF18723D),
    successSoft = Color(0x2218723D),
    warning = Color(0xFF825500),
    scrim = Color(0x66000000),
)

internal val LocalClipVaultPalette = staticCompositionLocalOf { ClipVaultDarkPalette }

object ClipVaultColors {
    val Background: Color
        @Composable get() = LocalClipVaultPalette.current.background
    val Surface: Color
        @Composable get() = LocalClipVaultPalette.current.surface
    val SurfaceHigh: Color
        @Composable get() = LocalClipVaultPalette.current.surfaceHigh
    val SurfaceHighest: Color
        @Composable get() = LocalClipVaultPalette.current.surfaceHighest
    val Outline: Color
        @Composable get() = LocalClipVaultPalette.current.outline
    val OutlineFaint: Color
        @Composable get() = LocalClipVaultPalette.current.outlineFaint
    val Primary: Color
        @Composable get() = LocalClipVaultPalette.current.primary
    val PrimaryDim: Color
        @Composable get() = LocalClipVaultPalette.current.primaryDim
    val PrimarySoft: Color
        @Composable get() = LocalClipVaultPalette.current.primarySoft
    val OnPrimary: Color
        @Composable get() = LocalClipVaultPalette.current.onPrimary
    val TextPrimary: Color
        @Composable get() = LocalClipVaultPalette.current.textPrimary
    val TextSecondary: Color
        @Composable get() = LocalClipVaultPalette.current.textSecondary
    val TextTertiary: Color
        @Composable get() = LocalClipVaultPalette.current.textTertiary
    val Error: Color
        @Composable get() = LocalClipVaultPalette.current.error
    val ErrorSoft: Color
        @Composable get() = LocalClipVaultPalette.current.errorSoft
    val Success: Color
        @Composable get() = LocalClipVaultPalette.current.success
    val SuccessSoft: Color
        @Composable get() = LocalClipVaultPalette.current.successSoft
    val Warning: Color
        @Composable get() = LocalClipVaultPalette.current.warning
    val Scrim: Color
        @Composable get() = LocalClipVaultPalette.current.scrim
}
