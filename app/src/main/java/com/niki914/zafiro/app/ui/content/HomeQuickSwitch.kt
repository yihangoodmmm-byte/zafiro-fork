package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.zafiro.api.model.ChatReasoningEffort
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.SavedConfigSummary
import com.niki914.zafiro.app.ui.model.home.HomeChatUiState
import com.niki914.zafiro.settings.model.LlmProtocol

/**
 * Home 的统一快捷选择器：模型与推理档位在同一处选择。
 *
 * 模型选择仍由 HomeChatViewModel 处理会话绑定和 Agent 切换；推理档位仍保存为
 * 下一轮回合的 ChatTurnOptions。这里仅负责渲染选项和发出选择动作。
 */
@Composable
internal fun HomeQuickSwitchSheet(
    visible: Boolean,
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

    OptionSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.ui_home_quick_switch),
        bodyModifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
        header = {
            Text(
                text = stringResource(R.string.ui_home_quick_switch_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            )
        },
    ) { dismissThen ->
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
                    onClick = { dismissThen { onSelectConfig(config.id) } },
                )
            }
        }
        OptionRow(
            title = stringResource(R.string.ui_home_quick_switch_manage_models),
            onClick = { dismissThen(onManageModels) },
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
                onClick = { dismissThen { onSelectReasoningEffort(choice) } },
            )
        }
    }
}

@Composable
internal fun HomeQuickSwitchChip(
    uiStateProvider: () -> HomeChatUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState = uiStateProvider()
    val activeConfig = uiState.displayConfig
    val title = activeConfig?.let { it.modelId.ifBlank { it.name } } ?: stringResource(R.string.app_name)
    val hasConfigs = uiState.savedConfigs.isNotEmpty()

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                enabled = hasConfigs,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hasConfigs) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.ui_home_quick_switch),
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}
