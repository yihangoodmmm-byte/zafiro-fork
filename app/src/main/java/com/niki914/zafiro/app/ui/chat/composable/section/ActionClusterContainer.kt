package com.niki914.zafiro.app.ui.chat.composable.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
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
        val outerAction = ActionUiModel(
            key = section.key,
            iconSource = ToolPresentation.IconSource.Vector(ToolPresentation.Multi),
            title = pluralStringResource(
                R.plurals.ui_tool_chain_count,
                section.actions.size,
                section.actions.size,
            ),
            isExpanded = section.isExpanded,
            isFailed = section.actions.any { it.isFailed },
            isInterrupted = section.actions.any { it.isInterrupted },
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
