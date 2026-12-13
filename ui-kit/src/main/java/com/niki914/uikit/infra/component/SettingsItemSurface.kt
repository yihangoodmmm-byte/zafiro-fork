package com.niki914.uikit.infra.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.niki914.uikit.base.theme.LocalAppearancePrefs
import com.niki914.uikit.base.theme.LocalReduceMotion
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsItemSurface(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = 64.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
    hapticFeedbackType: HapticFeedbackType? = HapticFeedbackType.ContextClick,
    highlightPulseKey: Any? = null,
    highlightPulseDurationMillis: Int = 500,
    shape: Shape = RectangleShape,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** 行内次级点击目标（如尾随「编辑」文字）的窗口坐标，命中时优先于 onClick。 */
    onTrailingActionClick: (() -> Unit)? = null,
    trailingActionBoundsInWindow: Rect? = null,
    selected: Boolean? = null,
    checked: Boolean? = null,
    trailingActionLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentOnTrailingActionClick by rememberUpdatedState(onTrailingActionClick)
    val currentTrailingBounds by rememberUpdatedState(trailingActionBoundsInWindow)
    val splitTarget = onTrailingActionClick != null
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val isInteractive = enabled && (
            currentOnClick != null ||
                    currentOnTrailingActionClick != null ||
                    currentOnLongClick != null
            )

    val restingColor = Color.Transparent
    val pressedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    var backgroundColor by remember { mutableStateOf(restingColor) }
    var surfaceOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    val animatedBackgroundColor by animateColorAsState(
        targetValue = if (isInteractive || (enabled && highlightPulseKey != null)) {
            if (pressed || focused) pressedColor else backgroundColor
        } else {
            restingColor
        },
        animationSpec = tween(durationMillis = if (LocalReduceMotion.current || pressed) 0 else 150),
        label = "settingsItemSurfaceBackground",
    )

    LaunchedEffect(highlightPulseKey) {
        if (highlightPulseKey != null) {
            backgroundColor = pressedColor
            delay(highlightPulseDurationMillis.coerceAtLeast(0).toLong())
            backgroundColor = restingColor
        }
    }

    val activate = {
        currentOnClick?.let {
            val feedback = when (checked) {
                true -> HapticFeedbackType.ToggleOff
                false -> HapticFeedbackType.ToggleOn
                null -> hapticFeedbackType
            }
            feedback?.let(haptics::performHapticFeedback)
            it()
        }
        Unit
    }
    val longActivate = if (onLongClick != null) {
        {
            if (splitTarget) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnLongClick?.invoke()
            Unit
        }
    } else null
    val interactiveModifier = if (!splitTarget) {
        when {
            selected != null && onClick != null -> Modifier.selectable(
                selected = selected, enabled = enabled, role = Role.RadioButton,
                interactionSource = interaction, indication = null, onClick = activate,
            )
            checked != null -> Modifier.toggleable(
                value = checked, enabled = enabled && onClick != null, role = Role.Switch,
                interactionSource = interaction, indication = null, onValueChange = { activate() },
            )
            onClick != null || onLongClick != null -> Modifier.combinedClickable(
                enabled = enabled, role = Role.Button, interactionSource = interaction,
                indication = null, onClick = activate, onLongClick = longActivate,
            )
            else -> Modifier
        }
    } else if (isInteractive) {
        Modifier
            .semantics(mergeDescendants = true) {
                if (currentOnClick != null) this.onClick { activate(); true }
                if (longActivate != null) this.onLongClick { longActivate(); true }
                if (trailingActionLabel != null) {
                    customActions = listOf(CustomAccessibilityAction(trailingActionLabel) {
                        hapticFeedbackType?.let(haptics::performHapticFeedback)
                        currentOnTrailingActionClick?.invoke()
                        true
                    })
                }
            }
            .onGloballyPositioned { surfaceOriginInWindow = it.positionInWindow() }
            .pointerInput(
                currentOnClick,
                currentOnLongClick,
                currentOnTrailingActionClick,
                hapticFeedbackType
            ) {
                detectTapGestures(
                    onPress = {
                        backgroundColor = pressedColor
                        try {
                            tryAwaitRelease()
                        } finally {
                            backgroundColor = restingColor
                        }
                    },
                    onTap = { offset ->
                        hapticFeedbackType?.let(haptics::performHapticFeedback)
                        val bounds = currentTrailingBounds
                        val trailing = currentOnTrailingActionClick
                        // 单一 pointerInput 内做命中分发，按压整行变色，不出现局部 ripple 割裂
                        if (trailing != null && bounds != null &&
                            bounds.contains(offset + surfaceOriginInWindow)
                        ) {
                            trailing()
                        } else {
                            currentOnClick?.invoke()
                        }
                    },
                    onLongPress = if (currentOnLongClick != null) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnLongClick?.invoke()
                        }
                    } else null,
                )
            }
    } else Modifier

    val poster = LocalAppearancePrefs.current.posterTypography
    val resolvedMinHeight = if (poster) minHeight + 12.dp else minHeight
    val resolvedPadding = if (poster) {
        PaddingValues(horizontal = 20.dp, vertical = 24.dp)
    } else {
        contentPadding
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(animatedBackgroundColor, shape)
            .heightIn(min = resolvedMinHeight)
            .then(interactiveModifier)
            .padding(resolvedPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
