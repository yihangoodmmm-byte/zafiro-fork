package com.niki914.zafiro.app.ui.content.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.uikit.infra.component.MaterialTintLiquidButton
import com.niki914.zafiro.app.R
import com.niki914.zafiro.api.model.ApprovalRequest

/**
 * CONFIRM 型执行规则的用户确认对话框（永不超时，PRD §3）。
 */
@Composable
internal fun ToolPermissionDialog(
    request: ApprovalRequest.ToolExecution,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
    onStop: (() -> Unit)? = null,
) {
    LiquidDialog(
        visible = true,
        onDismissRequest = onDeny,
        dismissOnBackgroundTap = false,
        title = {
            Text(
                text = stringResource(R.string.agent_resident_title_waiting_approval),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.batch06_approval_tool, request.toolName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(
                    R.string.batch06_approval_target,
                    request.target ?: stringResource(R.string.batch06_target_in_operation),
                ))
                request.identity?.let { Text(stringResource(R.string.batch06_approval_identity, it)) }
                Text(stringResource(R.string.batch06_approval_operation))
                SelectionContainer {
                    Text(
                        text = request.command,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(10.dp),
                    )
                }
                Text(stringResource(R.string.batch06_approval_effect))
                Text(
                    text = stringResource(
                        R.string.tool_permission_matched_rule,
                        request.ruleName,
                        request.matchedPattern,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                onStop?.let { stop ->
                    TextButton(onClick = stop) { Text(stringResource(R.string.agent_resident_action_stop)) }
                }
            }
        },
        actions = {
            MaterialTintLiquidButton(
                text = stringResource(R.string.tool_permission_deny),
                onClick = onDeny,
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            MaterialTintLiquidButton(
                text = stringResource(R.string.batch06_allow_once),
                onClick = onAllow,
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    )
}
