package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
    val reasoningChoices = remember { listOf<ChatReasoningEffort?>(null) + ChatReasoningEffort.entries }

    OptionSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.ui_home_quick_switch),
        bodyModifier = Modifier.verticalScroll(rememberScrollState()),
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
        if (canSwitchModel) {
            orderedConfigs.forEach { config ->
                OptionRow(
                    title = when {
                        config.modelId.isBlank() || config.modelId == config.name -> config.name
                        else -> "${config.name} · ${config.modelId}"
                    },
                    checked = config.id == activeConfigId,
                    onClick = { dismissThen { onSelectConfig(config.id) } },
                )
            }
        } else {
            Text(
                text = stringResource(R.string.ui_home_quick_switch_model_busy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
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
    val title = activeConfig?.name ?: stringResource(R.string.app_name)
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
