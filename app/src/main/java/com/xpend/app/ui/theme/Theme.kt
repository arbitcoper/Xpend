package com.xpend.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

object XpendColors {
    val DarkBg = Color(0xFF0B0B0F)
    val DarkCard = Color(0xFF15151B)
    val DarkCardAlt = Color(0xFF1E1E26)
    val DarkBorder = Color(0xFF2B2B36)
    val DarkMuted = Color(0xFFA0A0AE)

    val LightBg = Color(0xFFF6F7FB)
    val LightCard = Color(0xFFFFFFFF)
    val LightCardAlt = Color(0xFFEDEEF4)
    val LightBorder = Color(0xFFE0E2EC)
    val LightMuted = Color(0xFF5E5E6E)

    val AccentViolet = Color(0xFF8B5CF6)
    val AccentCyan = Color(0xFF06B6D4)
    val Positive = Color(0xFF22C55E)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
}

private val DarkScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = XpendColors.DarkBg,
    primaryContainer = Color(0xFF272732),
    onPrimaryContainer = Color.White,
    secondary = XpendColors.AccentViolet,
    onSecondary = Color.White,
    background = XpendColors.DarkBg,
    onBackground = Color(0xFFF8F8FC),
    surface = XpendColors.DarkCard,
    onSurface = Color(0xFFF8F8FC),
    surfaceVariant = XpendColors.DarkCardAlt,
    onSurfaceVariant = XpendColors.DarkMuted,
    outline = XpendColors.DarkBorder
)

private val LightScheme = lightColorScheme(
    primary = XpendColors.DarkBg,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E9F2),
    onPrimaryContainer = XpendColors.DarkBg,
    secondary = XpendColors.AccentViolet,
    onSecondary = Color.White,
    background = XpendColors.LightBg,
    onBackground = Color(0xFF101016),
    surface = XpendColors.LightCard,
    onSurface = Color(0xFF101016),
    surfaceVariant = XpendColors.LightCardAlt,
    onSurfaceVariant = XpendColors.LightMuted,
    outline = XpendColors.LightBorder
)

@Composable
fun XpendTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useBackgroundSurface: Boolean = true,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode && useBackgroundSurface) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    val scheme = if (darkTheme) DarkScheme else LightScheme
    MaterialTheme(colorScheme = scheme) {
        if (useBackgroundSurface) {
            Surface(
                color = scheme.background,
                contentColor = scheme.onBackground
            ) {
                content()
            }
        } else {
            content()
        }
    }
}
