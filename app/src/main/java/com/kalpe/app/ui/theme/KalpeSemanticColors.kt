package com.kalpe.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Adaptive semantic colors for Kálpe's sober executive graphite & navy palette.
 * Ensures AA+ contrast in both light and dark modes for status badges, KPI accents,
 * dividers, and financial indicators without neon glow.
 */
@Immutable
data class KalpeSemanticColors(
    val navy: Color,
    val navyContainer: Color,
    val onNavyContainer: Color,
    val slate: Color,
    val slateContainer: Color,
    val onSlateContainer: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val isDark: Boolean
)

val LightKalpeSemanticColors = KalpeSemanticColors(
    navy = NavyPrimary,
    navyContainer = NavyContainer,
    onNavyContainer = OnNavyContainer,
    slate = CyanSecondary,
    slateContainer = CyanContainer,
    onSlateContainer = OnCyanContainer,
    success = EmeraldSuccess,
    successContainer = EmeraldContainer,
    warning = AmberTertiary,
    warningContainer = AmberContainer,
    danger = CrimsonDanger,
    dangerContainer = CrimsonContainer,
    isDark = false
)

val DarkKalpeSemanticColors = KalpeSemanticColors(
    navy = NavyPrimaryNight,
    navyContainer = NavyContainerNight,
    onNavyContainer = OnNavyContainerNight,
    slate = CyanSecondaryNight,
    slateContainer = CyanContainerNight,
    onSlateContainer = OnCyanContainerNight,
    success = Color(0xFF5EEAD4),
    successContainer = Color(0xFF142D2B),
    warning = AmberTertiaryNight,
    warningContainer = AmberContainerNight,
    danger = Color(0xFFFCA5A5),
    dangerContainer = Color(0xFF451A1A),
    isDark = true
)

val LocalKalpeSemanticColors = staticCompositionLocalOf { LightKalpeSemanticColors }

val kalpeColors: KalpeSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalKalpeSemanticColors.current
