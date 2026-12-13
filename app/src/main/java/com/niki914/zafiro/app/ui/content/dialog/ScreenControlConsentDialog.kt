package com.niki914.zafiro.app.ui.content.dialog

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.unit.dp
import com.niki914.zafiro.api.model.ApprovalRequest
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.uikit.infra.component.MaterialTintLiquidButton
import com.niki914.zafiro.app.R

/**
 * 屏幕控制知情同意对话框（无障碍 + 悬浮窗）。
 */
@Composable
internal fun ScreenControlConsentDialog(
    request: ApprovalRequest.ScreenControlConsent,
    onAgree: () -> Unit,
    onDeny: () -> Unit,
    onStop: (() -> Unit)? = null,
) {
    LiquidDialog(
        visible = true,
        onDismissRequest = onDeny,
        dismissOnBackgroundTap = false,
        title = {
            Text(
                text = stringResource(R.string.screen_control_consent_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                request.toolName?.let { Text(stringResource(R.string.batch06_approval_tool, it)) }
                request.operation?.let { operation -> SelectionContainer { Text(operation) } }
                Text(
                    text = stringResource(R.string.batch06_screen_effect) + "\n\n" +
                        stringResource(R.string.screen_control_consent_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                onStop?.let { stop ->
                    TextButton(onClick = stop) { Text(stringResource(R.string.agent_resident_action_stop)) }
                }
            }
        },
        actions = {
            MaterialTintLiquidButton(
                text = stringResource(R.string.screen_control_consent_deny),
                onClick = onDeny,
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            MaterialTintLiquidButton(
                text = stringResource(R.string.screen_control_consent_agree),
                onClick = onAgree,
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    )
}
