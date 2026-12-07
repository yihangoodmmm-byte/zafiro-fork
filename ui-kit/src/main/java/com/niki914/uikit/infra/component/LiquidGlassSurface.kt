package com.niki914.uikit.infra.component

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.niki914.uikit.base.theme.LocalAppearancePrefs

/**
 * 毛玻璃液态面：按 [com.niki914.uikit.base.theme.AppearancePrefs] 决定是否上玻璃。
 *
 * 关闭开关或拿不到 backdrop 时退回实色 [fallback]，保证布局与命中区完全一致。
 * 配色不参与：玻璃底色就是调用方传的 [fallback]，只是按不透明度透出下层内容。
 */
@Composable
fun Modifier.liquidGlass(
    backdrop: Backdrop?,
    shape: Shape,
    fallback: Color,
): Modifier {
    val prefs = LocalAppearancePrefs.current
    if (!prefs.liquidGlassEnabled || backdrop == null) {
        return this.background(fallback, shape)
    }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = { blur(prefs.liquidGlassBlur.toPx()) },
        onDrawSurface = { drawRect(fallback.copy(alpha = prefs.liquidGlassOpacity)) },
    )
}
