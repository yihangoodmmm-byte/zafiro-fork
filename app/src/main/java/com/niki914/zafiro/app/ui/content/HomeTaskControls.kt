package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.zafiro.api.model.ChatReasoningEffort
import com.niki914.zafiro.api.model.ChatTurnOptions
import com.niki914.zafiro.app.R
import com.niki914.zafiro.business.files.WorkspaceAccess

@Composable
internal fun HomeWorkspaceSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    path: String?,
    resolving: Boolean,
    access: WorkspaceAccess?,
    onAuthorize: () -> Unit,
    onOpenWorkbench: () -> Unit,
    onPickDirectory: () -> Unit,
    onEnterPath: () -> Unit,
    onClear: () -> Unit,
) {
    OptionSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.ui_home_workspace_title),
        bodyModifier = Modifier.verticalScroll(rememberScrollState()),
        header = {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                if (path != null) Text(workspaceName(path), style = MaterialTheme.typography.titleMedium)
                SelectionContainer {
                    Text(
                        text = path ?: stringResource(R.string.ui_home_workspace_none),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    text = stringResource(R.string.workspace_scope_hint) + " " + stringResource(R.string.workspace_unbind_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (path != null || resolving) {
                    Text(
                        text = stringResource(when {
                            resolving || access == null -> R.string.ui_home_workspace_busy
                            access == WorkspaceAccess.PermissionRequired -> R.string.workspace_permission_lost
                            access == WorkspaceAccess.Unavailable -> R.string.workspace_directory_unavailable
                            else -> R.string.workspace_ready
                        }),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
    ) { dismissThen ->
        if (!resolving) {
            if (access == WorkspaceAccess.Available && path != null) {
                OptionRow(title = stringResource(R.string.workspace_open_workbench), onClick = { dismissThen(onOpenWorkbench) })
            }
            if (access == WorkspaceAccess.PermissionRequired) {
                OptionRow(title = stringResource(R.string.workspace_reauthorize), onClick = { dismissThen(onAuthorize) })
            }
            OptionRow(
                title = stringResource(if (path == null) R.string.ui_home_workspace_pick else R.string.ui_home_workspace_change),
                leadingContent = { Icon(Icons.Default.Folder, contentDescription = null) },
                onClick = { dismissThen(onPickDirectory) },
            )
            OptionRow(
                title = stringResource(R.string.ui_home_workspace_enter_path),
                onClick = { dismissThen(onEnterPath) },
            )
            if (path != null) {
                OptionRow(
                    title = stringResource(R.string.ui_home_workspace_clear),

                    leadingContent = { Icon(Icons.Default.Close, contentDescription = null) },
                    onClick = { dismissThen(onClear) },
                )
            }
        }
    }
}

@Composable
internal fun HomeTaskOptionsSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    options: ChatTurnOptions,
    onToggleWorkflow: () -> Unit,
    onToggleReasoningGuide: () -> Unit,
) {
    val optionsTitle = stringResource(R.string.ui_home_task_options)
    OptionSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = optionsTitle,
        bodyModifier = Modifier.verticalScroll(rememberScrollState()),
        header = {
            Text(
                text = stringResource(R.string.ui_home_task_options_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            )
        },
    ) { _ ->
        OptionRow(
            title = stringResource(R.string.ui_home_workflow_toggle),
            checked = options.workflowEnabled,
            modifier = Modifier.semantics { selected = options.workflowEnabled },
            onClick = onToggleWorkflow,
        )
        OptionRow(
            title = stringResource(R.string.ui_home_reasoning_guide),
            checked = options.reasoningGuideEnabled,
            modifier = Modifier.semantics { selected = options.reasoningGuideEnabled },
            onClick = onToggleReasoningGuide,
        )
    }
}

@Composable
internal fun homeReasoningEffortLabel(effort: ChatReasoningEffort?): String = stringResource(when (effort) {
    null -> R.string.ui_home_reasoning_effort_follow
    ChatReasoningEffort.Adaptive -> R.string.ui_home_reasoning_effort_adaptive
    ChatReasoningEffort.Off -> R.string.ui_home_reasoning_effort_off
    ChatReasoningEffort.Minimal -> R.string.ui_home_reasoning_effort_minimal
    ChatReasoningEffort.ExtraHigh -> R.string.ui_home_reasoning_effort_xhigh
    ChatReasoningEffort.Max -> R.string.ui_home_reasoning_effort_max
    ChatReasoningEffort.Low -> R.string.ui_home_reasoning_effort_low
    ChatReasoningEffort.Medium -> R.string.ui_home_reasoning_effort_medium
    ChatReasoningEffort.High -> R.string.ui_home_reasoning_effort_high
})

internal fun workspaceName(path: String): String = path.trimEnd('/').substringAfterLast('/').ifBlank { "/" }
