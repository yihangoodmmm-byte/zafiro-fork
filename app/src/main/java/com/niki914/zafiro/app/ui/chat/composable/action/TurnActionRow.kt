package com.niki914.zafiro.app.ui.chat.composable.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.home.ActionSource

/** 只显示有目标的动作。最新一轮还未产生回答时，重发入口留在问题侧。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TurnActionRow(
    source: ActionSource,
    onCopy: (() -> Unit)?,
    onReGenerate: (() -> Unit)?,
    onEditPrompt: (() -> Unit)? = null,
    onReadAloud: (() -> Unit)? = null,
    isReadingAloud: Boolean = false,
    onMore: (() -> Unit)? = null,
) {
    val user = source == ActionSource.User
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (user) Arrangement.End else Arrangement.Start,
    ) {
        if (onCopy != null) {
            MessageButton(Icons.Outlined.ContentCopy, stringResource(R.string.read_copy), onCopy)
        }
        if (onReadAloud != null) {
            MessageButton(
                if (isReadingAloud) Icons.Default.Stop else Icons.Default.VolumeUp,
                stringResource(if (isReadingAloud) R.string.ui_voice_read_stop else R.string.ui_voice_read),
                onReadAloud,
            )
        }
        if (onReGenerate != null) {
            MessageButton(Icons.Default.Refresh, stringResource(R.string.read_regenerate), onReGenerate)
        }
        if (onEditPrompt != null) {
            TextButton(onClick = onEditPrompt) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp))
                Text(stringResource(R.string.read_edit_prompt))
            }
        }
        if (onMore != null) {
            MessageButton(Icons.Default.MoreHoriz, stringResource(R.string.read_options), onMore)
        }
    }
}

/** 翻页与操作栏分离，点按展示操作时仍能直接比较各版本。 */
@Composable
internal fun BranchPager(index: Int, count: Int, enabled: Boolean, onSwitch: (Int) -> Unit) {
    if (count <= 1 || index !in 1..count) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        MessageButton(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            stringResource(R.string.read_prev),
            onClick = { onSwitch(-1) },
            enabled = enabled && index > 1,
        )
        Text(
            text = stringResource(R.string.read_version, index, count),
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MessageButton(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            stringResource(R.string.read_next),
            onClick = { onSwitch(1) },
            enabled = enabled && index < count,
        )
    }
}

@Composable
private fun MessageButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(19.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.35f),
        )
    }
}
