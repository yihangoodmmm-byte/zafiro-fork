package com.niki914.uikit.base

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.niki914.uikit.base.theme.AppearancePrefs
import com.niki914.uikit.base.theme.DarkColorScheme
import com.niki914.uikit.base.theme.LightColorScheme
import com.niki914.uikit.base.theme.LocalAppearancePrefs
import com.niki914.uikit.base.theme.buildTypography

fun resolveThemeColorScheme(darkTheme: Boolean): ColorScheme =
    if (darkTheme) DarkColorScheme else LightColorScheme

/** 全局深色模式单一来源，由 BaseTheme 提供；所有深色判断必须读它而非 isSystemInDarkTheme。 */
val LocalAppDarkTheme = staticCompositionLocalOf { false }

@Composable
fun BaseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    paintWindowBackground: Boolean = true,
    /** 外观偏好：玻璃质感与排版密度；配色不受它影响。 */
    appearance: AppearancePrefs = AppearancePrefs(),
    content: @Composable () -> Unit, // 实际要应用主题的 Composable 内容
) {
    val colorScheme = resolveThemeColorScheme(darkTheme)

    // 系统栏样式跟随应用主题（唯一来源，运行时切主题即时生效）。
    // enableEdgeToEdge 默认按【系统】昼夜决定纱罩与导航栏图标颜色；应用内主题与系统
    // 不一致时（系统浅色 + 应用深色），返回键导航的设备上会被系统对比度强制渲染成
    // 一条突兀的浅色导航栏底带。这里统一改为透明底 + 按应用主题控制图标亮暗；
    // 26-28 没有对比度开关，透明底会让三键导航键不可见，退回半透明纱罩。
    val view = LocalView.current
    if (!view.isInEditMode) { // 避免在预览模式下执行
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                // 控制状态栏/导航栏图标颜色，根据应用主题亮暗调整
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
            // 页面自身不画背景（透出 window），必须跟随应用主题而非系统 DayNight
            if (paintWindowBackground) {
                window.decorView.setBackgroundColor(colorScheme.background.toArgb())
            }
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                window.isNavigationBarContrastEnforced = false
            } else {
                window.navigationBarColor =
                    if (darkTheme) DarkSystemBarScrim else LightSystemBarScrim
            }
        }
    }

    CompositionLocalProvider(
        LocalAppDarkTheme provides darkTheme,
        LocalAppearancePrefs provides appearance,
    ) {
        // 应用 MaterialTheme
        MaterialTheme(
            colorScheme = colorScheme, // 使用选择的颜色方案
            typography = buildTypography(appearance.posterTypography),
            content = content // 渲染传入的内容
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** 与 androidx.activity EdgeToEdge 默认纱罩一致：26-28 三键导航下代替透明底，保证导航键可见。 */
private const val LightSystemBarScrim = 0xE6FFFFFF.toInt()
private const val DarkSystemBarScrim = 0x801B1B1B.toInt()
