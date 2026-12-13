package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.zafiro.api.model.ChatReasoningEffort
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.SavedConfigSummary
import com.niki914.zafiro.app.ui.model.home.HomeChatUiState
import com.niki914.zafiro.app.ui.model.home.ModelEntry
import com.niki914.zafiro.settings.model.LlmProtocol

/**
 * Home 的统一快捷选择器：模型与推理档位在同一处选择。
 *
 * 模型选择仍由 HomeChatViewModel 处理会话绑定和 Agent 切换；推理档位仍保存为
 * 下一轮回合的 ChatTurnOptions。这里仅负责渲染选项和发出选择动作。
 */
@Composable
private fun HomeQuickSwitchPanel(
    onDismissRequest: () -> Unit,
    configs: List<SavedConfigSummary>,
    onManageModels: () -> Unit,
    activeConfigId: String?,
    canSwitchModel: Boolean,
    reasoningEffort: ChatReasoningEffort?,
    onSelectConfig: (String) -> Unit,
    onSelectReasoningEffort: (ChatReasoningEffort?) -> Unit,
) {
    val orderedConfigs = remember(configs, activeConfigId) {
        val active = configs.firstOrNull { it.id == activeConfigId }
        if (active == null) configs else listOf(active) + configs.filterNot { it.id == active.id }
    }
    val active = configs.firstOrNull { it.id == activeConfigId }
    val reasoningChoices = listOf<ChatReasoningEffort?>(null) + ChatReasoningEffort.entries.filter { effort ->
        when {
            active?.protocol == LlmProtocol.AnthropicMessages -> effort !in setOf(ChatReasoningEffort.Minimal, ChatReasoningEffort.ExtraHigh)
            active?.protocol == LlmProtocol.DeepSeek && active.modelId.startsWith("deepseek-v4-") ->
                effort in setOf(ChatReasoningEffort.Off, ChatReasoningEffort.Adaptive, ChatReasoningEffort.High, ChatReasoningEffort.Max)
            else -> effort != ChatReasoningEffort.Adaptive
        }
    }

    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val positionProvider = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
                val below = anchorBounds.bottom + gap
                val above = anchorBounds.top - gap - popupContentSize.height
                return IntOffset(
                    (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxX),
                    (if (above >= 0 || below > maxY) above else below).coerceIn(0, maxY),
                )
            }
        }
    }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier.widthIn(min = 248.dp, max = 340.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 12.dp,
        ) {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.ui_home_quick_switch_models),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                if (!canSwitchModel) {
                    Text(
                        text = stringResource(R.string.ui_home_quick_switch_model_busy),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
                orderedConfigs.groupBy { it.providerBrandName }.forEach { (provider, models) ->
                    Text(
                        text = provider,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                    models.forEach { config ->
                        OptionRow(
                            title = when {
                                config.modelId.isBlank() || config.modelId == config.name -> config.name
                                config.name == provider -> config.modelId
                                else -> "${config.modelId} · ${config.name}"
                            },
                            checked = config.id == activeConfigId,
                            enabled = canSwitchModel,
                            onClick = { onDismissRequest(); onSelectConfig(config.id) },
                        )
                    }
                }
                OptionRow(
                    title = stringResource(R.string.ui_home_quick_switch_manage_models),
                    onClick = { onDismissRequest(); onManageModels() },
                )
                Text(
                    text = stringResource(R.string.ui_home_quick_switch_reasoning),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                reasoningChoices.forEach { choice ->
                    OptionRow(
                        title = homeReasoningEffortLabel(choice),
                        checked = choice == reasoningEffort,
                        onClick = { onDismissRequest(); onSelectReasoningEffort(choice) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeQuickSwitchIsland(
    uiStateProvider: () -> HomeChatUiState,
    onClick: () -> Unit,
    onDismissRequest: () -> Unit,
    onManageModels: () -> Unit,
    onSelectConfig: (String) -> Unit,
    onSelectReasoningEffort: (ChatReasoningEffort?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState = uiStateProvider()
    val activeConfig = uiState.displayConfig
    val title = when (uiState.modelEntry) {
        ModelEntry.Ready -> activeConfig?.let { it.modelId.ifBlank { it.name } }.orEmpty()
        ModelEntry.Setup -> stringResource(R.string.chat_composer_setup_model)
        ModelEntry.Choose -> stringResource(R.string.ui_onboard_configure_model_catalog_open)
        ModelEntry.Retry -> stringResource(R.string.start_retry)
        ModelEntry.Loading -> stringResource(R.string.start_loading)
    }
    val hasConfigs = uiState.savedConfigs.isNotEmpty()

    Box(modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .clickable(
                    enabled = !uiState.isLoadingConversation && uiState.modelEntry != ModelEntry.Loading,
                    role = Role.Button,
                    onClick = onClick,
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                color = if (activeConfig == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            uiState.turnOptions.reasoningEffort?.takeIf { activeConfig != null }?.let { effort ->
                Text(
                    text = homeReasoningEffortLabel(effort),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 56.dp),
                )
            }
            if (hasConfigs && uiState.modelEntry != ModelEntry.Retry) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.ui_home_quick_switch),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (uiState.isQuickSwitchVisible && hasConfigs) {
            HomeQuickSwitchPanel(
                onDismissRequest = onDismissRequest,
                configs = uiState.savedConfigs,
                onManageModels = onManageModels,
                activeConfigId = uiState.activeConfigId,
                canSwitchModel = uiState.canSwitchModel,
                reasoningEffort = uiState.turnOptions.reasoningEffort,
                onSelectConfig = onSelectConfig,
                onSelectReasoningEffort = onSelectReasoningEffort,
            )
        }
    }
}
