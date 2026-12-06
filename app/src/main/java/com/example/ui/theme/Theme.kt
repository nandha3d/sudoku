package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SudokuBoardColors(
    val gridBackground: Color,
    val cellSelected: Color,
    val cellPeer: Color,
    val cellSameDigit: Color,
    val cellHintHighlight: Color,
    val cellErrorBg: Color,
    val cellCoopFlash: Color,
    val givenDigit: Color,
    val userDigit: Color,
    val errorDigit: Color,
    val noteDigit: Color,
    val noteHighlight: Color,
    val thinLine: Color,
    val thickLine: Color,
    val goldAccent: Color,
    val emeraldAccent: Color
)

val LocalSudokuBoardColors = staticCompositionLocalOf {
    DarkBoardColors
}

private val DarkBoardColors = SudokuBoardColors(
    gridBackground = ObsidianSurface,
    cellSelected = Color(0xFF2855A8),
    cellPeer = Color(0xFF1A2845),
    cellSameDigit = Color(0xFF243B6B),
    cellHintHighlight = Color(0xFF4C3A14),
    cellErrorBg = Color(0xFF4D1A26),
    cellCoopFlash = Color(0xFF124034),
    givenDigit = IvoryInk,
    userDigit = Color(0xFF7CB2FF),
    errorDigit = CoralError,
    noteDigit = SlateMuted,
    noteHighlight = WarmAmberGold,
    thinLine = Color(0xFF273758),
    thickLine = Color(0xFF5D76A8),
    goldAccent = WarmAmberGold,
    emeraldAccent = EmeraldAccent
)

private val LightBoardColors = SudokuBoardColors(
    gridBackground = IvorySurface,
    cellSelected = Color(0xFFC5DBFF),
    cellPeer = Color(0xFFEDF2FA),
    cellSameDigit = Color(0xFFD6E5FF),
    cellHintHighlight = Color(0xFFFFF0C2),
    cellErrorBg = Color(0xFFFFD9DF),
    cellCoopFlash = Color(0xFFD2F5E5),
    givenDigit = MidnightInk,
    userDigit = RoyalCobalt,
    errorDigit = CrimsonError,
    noteDigit = SlateSecondaryLight,
    noteHighlight = DeepAmber,
    thinLine = Color(0xFFD5D0C3),
    thickLine = Color(0xFF26334D),
    goldAccent = DeepAmber,
    emeraldAccent = DeepEmerald
)

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCobalt,
    onPrimary = Color(0xFF061633),
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = CobaltBright,
    secondary = WarmAmberGold,
    onSecondary = Color(0xFF2B1D00),
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = WarmAmberGold,
    tertiary = EmeraldAccent,
    onTertiary = Color(0xFF04261B),
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = EmeraldAccent,
    background = ObsidianBg,
    onBackground = IvoryInk,
    surface = ObsidianSurface,
    onSurface = IvoryInk,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2F4166),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = CoralError,
    onError = Color(0xFF3D060F),
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralError
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalCobalt,
    onPrimary = Color.White,
    primaryContainer = RoyalCobaltContainer,
    onPrimaryContainer = Color(0xFF0A2463),
    secondary = DeepAmber,
    onSecondary = Color.White,
    secondaryContainer = LightAmberContainer,
    onSecondaryContainer = Color(0xFF422800),
    tertiary = DeepEmerald,
    onTertiary = Color.White,
    tertiaryContainer = LightEmeraldContainer,
    onTertiaryContainer = Color(0xFF043B27),
    background = IvoryBg,
    onBackground = MidnightInk,
    surface = IvorySurface,
    onSurface = MidnightInk,
    surfaceVariant = IvorySurfaceHigh,
    onSurfaceVariant = SlateSecondaryLight,
    surfaceContainerLowest = IvorySurface,
    surfaceContainerLow = IvoryBg,
    surfaceContainer = IvorySurfaceHigh,
    surfaceContainerHigh = IvorySurfaceHighest,
    surfaceContainerHighest = Color(0xFFD7D1C3),
    outline = IvoryOutline,
    outlineVariant = Color(0xFFE0DBD0),
    error = CrimsonError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = Color(0xFF690013)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SudokuArenaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val boardColors = if (darkTheme) DarkBoardColors else LightBoardColors

    CompositionLocalProvider(LocalSudokuBoardColors provides boardColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
