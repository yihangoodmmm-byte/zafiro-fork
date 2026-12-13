package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first

/** 列表与工具文本共用。松手后等惯性滚动结束再决定是否贴底，新拖动会取消这次等待。 */
@Composable
internal fun rememberScrollFollowState(
    interactionSource: InteractionSource,
    isScrollInProgress: () -> Boolean,
    isAtEnd: () -> Boolean,
): MutableState<Boolean> {
    val follow = remember(interactionSource) { mutableStateOf(true) }
    val scrolling by rememberUpdatedState(isScrollInProgress)
    val atEnd by rememberUpdatedState(isAtEnd)
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.filterIsInstance<DragInteraction>().collectLatest { drag ->
            when (drag) {
                is DragInteraction.Start -> follow.value = false
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    withFrameNanos { }
                    snapshotFlow { scrolling() }.first { moving -> !moving }
                    follow.value = atEnd()
                }
                else -> Unit
            }
        }
    }
    return follow
}
