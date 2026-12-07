// ui.theme/Type.kt
package com.niki914.uikit.base.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 常态正文字号（与历史一致：16sp / 24sp / 0.5sp 字距）。 */
private val BodyLargeDefault = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.5.sp,
)

/** 大字报正文：19sp，行高抬到 30sp，字距收到 0.2sp。 */
private val BodyLargePoster = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
    fontSize = 19.sp,
    lineHeight = 30.sp,
    letterSpacing = 0.2.sp,
)

private fun posterTextStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal,
    letterSpacing: Double = 0.0,
) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
)

/**
 * 主题排版：常态只覆盖 bodyLarge（其余沿用 Material 3 默认，行为与改动前完全一致）；
 * 大字报档位整体放大标题、正文与标签，并把行距一起抬开。
 *
 * 配色不在这里改，只改字号 / 字重 / 行高。
 */
internal fun buildTypography(poster: Boolean): Typography {
    val base = Typography()
    if (!poster) {
        return base.copy(bodyLarge = BodyLargeDefault)
    }
    return base.copy(
        displaySmall = posterTextStyle(40, 48, FontWeight.Bold),
        headlineLarge = posterTextStyle(34, 42, FontWeight.Bold),
        headlineMedium = posterTextStyle(30, 38, FontWeight.SemiBold),
        headlineSmall = posterTextStyle(27, 35, FontWeight.SemiBold),
        titleLarge = posterTextStyle(24, 32, FontWeight.SemiBold),
        titleMedium = posterTextStyle(20, 28, FontWeight.SemiBold),
        titleSmall = posterTextStyle(18, 26, FontWeight.Medium),
        bodyLarge = BodyLargePoster,
        bodyMedium = posterTextStyle(17, 26),
        bodySmall = posterTextStyle(15, 22),
        labelLarge = posterTextStyle(17, 24, FontWeight.Medium),
        labelMedium = posterTextStyle(15, 22, FontWeight.Medium),
        labelSmall = posterTextStyle(14, 20, FontWeight.Medium),
    )
}
