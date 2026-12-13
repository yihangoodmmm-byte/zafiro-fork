package com.niki914.zafiro.app.ui.chat.composable.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.niki914.zafiro.app.ui.chat.model.ToolAnomaly
import com.niki914.zafiro.app.ui.chat.model.toolAnomaly
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.chat.composable.action.StandaloneActionCard
import com.niki914.zafiro.app.ui.chat.model.ActionBodyUi
import com.niki914.zafiro.app.ui.chat.model.ActionUiModel
import com.niki914.zafiro.app.ui.chat.model.TurnSection
import com.niki914.zafiro.app.ui.content.BlockSpacing
import com.niki914.zafiro.app.ui.model.ToolPresentation

@Composable
internal fun ActionClusterContainer(
    section: TurnSection.ToolRun,
    modifier: Modifier = Modifier,
) {
    if (section.actions.isEmpty()) return

    if (section.actions.size == 1) {
        val singleAction = section.actions.first()
        StandaloneActionCard(
            action = singleAction,
            modifier = modifier,
        )
    } else {
        val running = section.actions.filter { it.isRunning }
        val anomalies = section.actions.mapNotNull { it.toolAnomaly }
        val count = pluralStringResource(R.plurals.ui_tool_chain_count, section.actions.size, section.actions.size)
        val runningText = when (running.size) {
            0 -> null
            1 -> stringResource(R.string.quickwin_running_action,
                running.single().titleRes?.let { stringResource(it) }
                    ?: stringResource(R.string.quickwin_generic_action))
            else -> pluralStringResource(R.plurals.quickwin_running_count, running.size, running.size)
        }
        val anomalyText = if (anomalies.isEmpty()) null else {
            val resource = when (anomalies.distinct().singleOrNull()) {
                ToolAnomaly.Failed -> R.plurals.quickwin_failed_count
                ToolAnomaly.Denied -> R.plurals.quickwin_denied_count
                ToolAnomaly.Interrupted -> R.plurals.quickwin_interrupted_count
                ToolAnomaly.Unknown -> R.plurals.quickwin_unknown_count
                null -> R.plurals.quickwin_anomaly_count
            }
            pluralStringResource(resource, anomalies.size, anomalies.size)
        }
        val outerAction = ActionUiModel(
            key = section.key,
            iconSource = ToolPresentation.IconSource.Vector(ToolPresentation.Multi),
            title = listOfNotNull(count, anomalyText, runningText).joinToString(" · "),
            isRunning = running.isNotEmpty(),
            isGroupSummary = true,
            hasGroupAnomaly = anomalies.isNotEmpty(),
            isExpanded = section.isExpanded,
            onToggle = section.onToggle,
            body = ActionBodyUi.Standard.Simple(),
        )

        StandaloneActionCard(
            action = outerAction,
            modifier = modifier,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(BlockSpacing)) {
                section.actions.forEach { toolAction ->
                    key(toolAction.key) { StandaloneActionCard(action = toolAction) }
                }
            }
        }
    }
}
