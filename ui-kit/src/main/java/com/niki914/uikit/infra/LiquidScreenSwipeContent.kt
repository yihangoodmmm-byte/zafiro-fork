package com.niki914.uikit.infra

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.niki914.uikit.base.theme.LocalReduceMotion

@Composable
fun <T> LiquidScreenSwipeContent(
    targetState: T,
    direction: TitleDirection,
    modifier: Modifier = Modifier,
    onTransitionActiveChanged: (Boolean) -> Unit = {},
    content: @Composable AnimatedContentScope.(targetState: T) -> Unit,
) {
    val reduced = LocalReduceMotion.current
    val transition = updateTransition(targetState, label = "liquid-screen-content")
    val active = !reduced && direction != TitleDirection.None &&
        (transition.currentState != transition.targetState || transition.isRunning)
    val onActiveChanged = rememberUpdatedState(onTransitionActiveChanged)
    LaunchedEffect(active) { onActiveChanged.value(active) }
    transition.AnimatedContent(
        modifier = modifier,
        transitionSpec = { liquidNavigationTransition(direction, reduced) },
        content = content,
    )
}
