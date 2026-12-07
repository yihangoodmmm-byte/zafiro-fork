package com.niki914.uikit.base.theme

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 外观偏好（不含配色）。配色由 [LightColorScheme] / [DarkColorScheme] 固定，此处只管
 * 玻璃质感与排版密度，两者互不干扰。
 *
 * @param liquidGlassEnabled 毛玻璃液态效果总开关；关闭后所有玻璃面退回实色。
 * @param liquidGlassBlur 模糊半径，0..48dp。
 * @param liquidGlassOpacity 玻璃底色不透明度，0.2..0.95。
 * @param posterTypography 大字报排版：放大标题与正文、加大行距与行高。
 */
data class AppearancePrefs(
    val liquidGlassEnabled: Boolean = true,
    val liquidGlassBlur: Dp = 24.dp,
    val liquidGlassOpacity: Float = 0.72f,
    val posterTypography: Boolean = false,
)

/** 全局外观单一来源，由 [com.niki914.uikit.base.BaseTheme] 提供。 */
val LocalAppearancePrefs: ProvidableCompositionLocal<AppearancePrefs> =
    staticCompositionLocalOf { AppearancePrefs() }
