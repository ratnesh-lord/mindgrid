package com.mindgrid.app.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.mindgrid.engine.catalog.Category

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Colours the board renderers need beyond the Material scheme. */
@Immutable
data class BoardPalette(
    val dark: Boolean,
    val board: Color,
    val cell: Color,
    val cellAlt: Color,
    val line: Color,
    val ink: Color,
    val muted: Color,
    val blocked: Color,
    val accent: Color,
    val path: Color,
    val number: Color,
    val logic: Color,
    val good: Color,
    val bad: Color,
)

val LocalBoardPalette = staticCompositionLocalOf {
    BoardPalette(
        false, Neutrals.SurfaceLight, Neutrals.SurfaceAltLight, Neutrals.PaperLight, Neutrals.LineLight, Neutrals.InkLight,
        Neutrals.MutedLight, Color(0xFF2A2830), AccentTheme.AURORA.primary, AccentTheme.AURORA.secondary,
        AccentTheme.AURORA.tertiary, AccentTheme.AURORA.primary, SuccessGreen, ErrorRed,
    )
}

fun categoryColor(category: Category, palette: BoardPalette): Color = when (category) {
    Category.PATH -> palette.path
    Category.NUMBER -> palette.number
    Category.LOGIC -> palette.logic
}

// Scrims behind three-button navigation (the same values as enableEdgeToEdge's defaults).
private val LIGHT_NAV_SCRIM = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_NAV_SCRIM = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@Composable
fun MindGridTheme(mode: ThemeMode = ThemeMode.SYSTEM, accent: AccentTheme = AccentTheme.AURORA, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // Status and navigation bar icons follow the app's theme, which can differ from the system setting.
    val activity = LocalActivity.current as? ComponentActivity
    if (activity != null) {
        DisposableEffect(activity, dark) {
            activity.enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                navigationBarStyle = SystemBarStyle.auto(LIGHT_NAV_SCRIM, DARK_NAV_SCRIM) { dark },
            )
            onDispose {}
        }
    }
    val primary = if (dark && accent == AccentTheme.MONO) Color(0xFFD0D0DA) else accent.primary
    val scheme = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = if (accent == AccentTheme.MONO) Color(0xFF15151A) else Color.White,
            primaryContainer = primary.copy(alpha = 0.22f).compositeOver(Neutrals.SurfaceDark),
            onPrimaryContainer = Neutrals.InkDark,
            secondary = accent.secondary,
            onSecondary = Color(0xFF06231F),
            secondaryContainer = accent.secondary.copy(alpha = 0.2f).compositeOver(Neutrals.SurfaceDark),
            onSecondaryContainer = Neutrals.InkDark,
            tertiary = accent.tertiary,
            onTertiary = Color(0xFF2B1A00),
            tertiaryContainer = accent.tertiary.copy(alpha = 0.2f).compositeOver(Neutrals.SurfaceDark),
            onTertiaryContainer = Neutrals.InkDark,
            background = Neutrals.PaperDark,
            onBackground = Neutrals.InkDark,
            surface = Neutrals.SurfaceDark,
            onSurface = Neutrals.InkDark,
            surfaceVariant = Neutrals.SurfaceAltDark,
            onSurfaceVariant = Neutrals.MutedDark,
            surfaceContainer = Neutrals.SurfaceDark,
            surfaceContainerHigh = Neutrals.SurfaceAltDark,
            surfaceContainerLow = Color(0xFF12161C),
            outline = Neutrals.LineDark,
            outlineVariant = Neutrals.LineDark,
            error = ErrorRed,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.14f).compositeOver(Neutrals.SurfaceLight),
            onPrimaryContainer = Neutrals.InkLight,
            secondary = accent.secondary,
            onSecondary = Color.White,
            secondaryContainer = accent.secondary.copy(alpha = 0.16f).compositeOver(Neutrals.SurfaceLight),
            onSecondaryContainer = Neutrals.InkLight,
            tertiary = accent.tertiary,
            onTertiary = Color(0xFF2B1A00),
            tertiaryContainer = accent.tertiary.copy(alpha = 0.18f).compositeOver(Neutrals.SurfaceLight),
            onTertiaryContainer = Neutrals.InkLight,
            background = Neutrals.PaperLight,
            onBackground = Neutrals.InkLight,
            surface = Neutrals.SurfaceLight,
            onSurface = Neutrals.InkLight,
            surfaceVariant = Neutrals.SurfaceAltLight,
            onSurfaceVariant = Neutrals.MutedLight,
            surfaceContainer = Neutrals.SurfaceLight,
            surfaceContainerHigh = Neutrals.SurfaceAltLight,
            surfaceContainerLow = Color(0xFFFAF9F6),
            outline = Neutrals.LineLight,
            outlineVariant = Neutrals.LineLight,
            error = ErrorRed,
        )
    }
    val board = if (dark) {
        BoardPalette(
            true, Neutrals.SurfaceDark, Neutrals.SurfaceAltDark, Color(0xFF1A2029), Neutrals.LineDark, Neutrals.InkDark,
            Neutrals.MutedDark, Color(0xFF05070A), primary, accent.secondary, accent.tertiary, primary, SuccessGreen, ErrorRed,
        )
    } else {
        BoardPalette(
            false, Neutrals.SurfaceLight, Neutrals.SurfaceAltLight, Color(0xFFF3F0EA), Neutrals.LineLight, Neutrals.InkLight,
            Neutrals.MutedLight, Color(0xFF2A2830), primary, accent.secondary, accent.tertiary, primary, SuccessGreen, ErrorRed,
        )
    }
    CompositionLocalProvider(LocalBoardPalette provides board) {
        MaterialTheme(colorScheme = scheme, typography = MindGridTypography, content = content)
    }
}
