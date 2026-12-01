package com.mindgrid.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mindgrid.app.R

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

private fun style(size: Int, weight: FontWeight, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Poppins,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

val MindGridTypography = Typography(
    displayLarge = style(48, FontWeight.Bold, 54, -0.02),
    displayMedium = style(40, FontWeight.Bold, 46, -0.02),
    displaySmall = style(32, FontWeight.Bold, 38, -0.015),
    headlineLarge = style(28, FontWeight.SemiBold, 34, -0.01),
    headlineMedium = style(24, FontWeight.SemiBold, 30, -0.01),
    headlineSmall = style(20, FontWeight.SemiBold, 26, -0.005),
    titleLarge = style(18, FontWeight.SemiBold, 24),
    titleMedium = style(16, FontWeight.SemiBold, 22),
    titleSmall = style(14, FontWeight.Medium, 20),
    bodyLarge = style(16, FontWeight.Normal, 24),
    bodyMedium = style(14, FontWeight.Normal, 21),
    bodySmall = style(12, FontWeight.Normal, 17),
    labelLarge = style(14, FontWeight.SemiBold, 18, 0.01),
    labelMedium = style(12, FontWeight.Medium, 16, 0.02),
    labelSmall = style(11, FontWeight.Medium, 14, 0.04),
)

/** Tabular figures so timers and counters don't jiggle. */
val Numeric = TextStyle(fontFamily = Poppins, fontFeatureSettings = "tnum")
