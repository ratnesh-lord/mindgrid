package com.mindgrid.app.ui.theme

import androidx.compose.ui.graphics.Color

/** Neutral surfaces for light ("paper") and dark ("night") modes. */
object Neutrals {
    val PaperLight = Color(0xFFF6F4EF)
    val SurfaceLight = Color(0xFFFFFFFF)
    val SurfaceAltLight = Color(0xFFEEEAE2)
    val InkLight = Color(0xFF1B1A20)
    val MutedLight = Color(0xFF6E6B76)
    val LineLight = Color(0xFFDCD6CB)

    val PaperDark = Color(0xFF0D1015)
    val SurfaceDark = Color(0xFF161B22)
    val SurfaceAltDark = Color(0xFF202731)
    val InkDark = Color(0xFFECEAE6)
    val MutedDark = Color(0xFF9B99A4)
    val LineDark = Color(0xFF2C343F)
}

/** Cosmetic colour themes. Unlocked by player level; never paid. */
/**
 * Colour themes. Most unlock with player level; [plusOnly] themes come with Grid Gym Plus, which also
 * unlocks every other theme straight away. Cosmetic only.
 */
enum class AccentTheme(
    val label: String,
    val unlockLevel: Int,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val plusOnly: Boolean = false,
) {
    AURORA("Aurora", 1, Color(0xFF7C6CF2), Color(0xFF13B8A6), Color(0xFFF5A524)),
    OCEAN("Ocean", 3, Color(0xFF2F80ED), Color(0xFF00B4D8), Color(0xFF5DD39E)),
    FOREST("Forest", 5, Color(0xFF2E9E6B), Color(0xFF8CC152), Color(0xFFE9B949)),
    SUNSET("Sunset", 8, Color(0xFFF2545B), Color(0xFFF7A072), Color(0xFFFFC857)),
    NEON("Neon", 12, Color(0xFFFF2E88), Color(0xFF00D5FF), Color(0xFFB6FF3B)),
    MONO("Monochrome", 16, Color(0xFF5A5A66), Color(0xFF8C8C98), Color(0xFFB5B5C0)),
    ROYAL("Royal", 0, Color(0xFF5B4BDB), Color(0xFFE0A526), Color(0xFFE5677F), plusOnly = true),
    SAKURA("Sakura", 0, Color(0xFFE0648F), Color(0xFF5DBB8A), Color(0xFF9C6ADE), plusOnly = true);

    /** Whether this theme can be chosen at [level], with or without Plus. */
    fun available(level: Int, plus: Boolean): Boolean = plus || (!plusOnly && level >= unlockLevel)

    companion object {
        fun fromName(name: String?): AccentTheme = entries.firstOrNull { it.name == name } ?: AURORA
    }
}

/** Distinct piece colours (dots, regions, tubes). Readable on both light and dark boards. */
val PieceColors: List<Color> = listOf(
    Color(0xFFE5484D), // red
    Color(0xFF3E7BFA), // blue
    Color(0xFF2EB67D), // green
    Color(0xFFF5C518), // yellow
    Color(0xFFF07F22), // orange
    Color(0xFF17B5C8), // cyan
    Color(0xFFD6409F), // magenta
    Color(0xFF8E5AE8), // purple
    Color(0xFF9BCF2E), // lime
    Color(0xFFA0704E), // brown
    Color(0xFFF28AB2), // pink
    Color(0xFF2C4FA3), // navy
    Color(0xFF6FD3B8), // mint
    Color(0xFFC79A2E), // gold
    Color(0xFF7A8794), // slate
    Color(0xFFB23A48), // maroon
)

fun pieceColor(index: Int): Color = PieceColors[((index % PieceColors.size) + PieceColors.size) % PieceColors.size]

/** Letters drawn on pieces in colour-blind mode. */
fun pieceLetter(index: Int): String = ('A' + (index % 26)).toString()

val SuccessGreen = Color(0xFF2EB67D)
val ErrorRed = Color(0xFFE5484D)
val WarningAmber = Color(0xFFF5A524)
