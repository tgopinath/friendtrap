package com.gopinath.friendtrap.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gopinath.friendtrap.designsystem.R

@OptIn(ExperimentalTextApi::class)
private fun jakarta(weight: Int) = Font(
    R.font.pjs, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Plus Jakarta Sans (variable, bundled, SIL OFL). */
val JakartaSans = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))

private fun style(size: Int, weight: Int, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = JakartaSans, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp,
    letterSpacing = tracking.em,
)

val FtTypography = Typography(
    displayLarge = style(44, 800, 50, -0.02),
    displayMedium = style(36, 800, 42, -0.02),
    displaySmall = style(30, 800, 36, -0.015),
    headlineLarge = style(28, 800, 34, -0.01),
    headlineMedium = style(24, 700, 30, -0.01),
    headlineSmall = style(20, 700, 26),
    titleLarge = style(18, 700, 24),
    titleMedium = style(16, 700, 22),
    titleSmall = style(14, 700, 20),
    bodyLarge = style(16, 500, 24),
    bodyMedium = style(14, 500, 20),
    bodySmall = style(12, 500, 16),
    labelLarge = style(15, 700, 20, 0.005),
    labelMedium = style(13, 600, 18),
    labelSmall = style(11, 700, 14, 0.04),
)
