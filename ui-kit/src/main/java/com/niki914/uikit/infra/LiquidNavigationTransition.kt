package com.niki914.uikit.infra

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

internal fun liquidNavigationTransition(direction: TitleDirection, reduced: Boolean): ContentTransform {
    if (reduced || direction == TitleDirection.None) {
        return ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
    }
    val sign = if (direction == TitleDirection.Forward) 1 else -1
    return ContentTransform(
        targetContentEnter = slideInHorizontally(tween(360)) { sign * it } + fadeIn(tween(360)),
        initialContentExit = slideOutHorizontally(tween(360)) { -sign * it } + fadeOut(tween(360)),
        sizeTransform = null,
    )
}
