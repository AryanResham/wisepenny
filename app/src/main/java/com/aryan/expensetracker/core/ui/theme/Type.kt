package com.aryan.expensetracker.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.R

// Inter from res/font; if those files are absent use FontFamily.SansSerif instead (see tasks/10)
val AppFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private fun appStyle(size: Int, weight: FontWeight, lineHeight: Int): TextStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontSize = size.sp,
    fontWeight = weight,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp,
)

private val MATERIAL_TYPOGRAPHY = Typography()

// sizes from the HANDOFF: title 28/600, section 17/600, body 15, meta 12-13, labels 11-12; unused slots only change family
val AppTypography: Typography = Typography(
    displayLarge = MATERIAL_TYPOGRAPHY.displayLarge.copy(fontFamily = AppFontFamily),
    displayMedium = MATERIAL_TYPOGRAPHY.displayMedium.copy(fontFamily = AppFontFamily),
    headlineLarge = MATERIAL_TYPOGRAPHY.headlineLarge.copy(fontFamily = AppFontFamily),
    headlineSmall = MATERIAL_TYPOGRAPHY.headlineSmall.copy(fontFamily = AppFontFamily),
    titleLarge = MATERIAL_TYPOGRAPHY.titleLarge.copy(fontFamily = AppFontFamily),
    displaySmall = appStyle(36, FontWeight.SemiBold, 36).copy(letterSpacing = (-0.72).sp),
    headlineMedium = appStyle(28, FontWeight.SemiBold, 34).copy(letterSpacing = (-0.56).sp),
    titleMedium = appStyle(17, FontWeight.SemiBold, 22),
    titleSmall = appStyle(15, FontWeight.SemiBold, 20),
    bodyLarge = appStyle(15, FontWeight.Normal, 20),
    bodyMedium = appStyle(14, FontWeight.Normal, 18),
    bodySmall = appStyle(13, FontWeight.Normal, 17),
    labelLarge = appStyle(14, FontWeight.Medium, 18),
    labelMedium = appStyle(13, FontWeight.SemiBold, 17),
    labelSmall = appStyle(12, FontWeight.Normal, 16),
)
