package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.home.AttachmentFailure
import com.niki914.zafiro.app.ui.model.home.AttachmentImport
import com.niki914.zafiro.app.ui.model.home.AttachmentSource
import com.niki914.zafiro.app.ui.model.home.FileAttachReason

@Composable
internal fun HomeAttachmentImportStatus(
    progress: AttachmentImport?,
    failures: List<AttachmentFailure>,
    onRetry: () -> Unit,
    onRemove: (AttachmentSource) -> Unit,
) {
    if (progress == null && failures.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (progress != null) {
            Text(
                stringResource(R.string.message_attach_progress, progress.completed, progress.total),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            LinearProgressIndicator(progress = { progress.completed.toFloat() / progress.total },
                modifier = Modifier.fillMaxWidth())
        }
        if (failures.isNotEmpty()) {
            Text(
                stringResource(R.string.message_attach_failed),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Column(Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState())) {
                failures.forEach { failed ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(failed.name ?: stringResource(R.string.message_attach_unknown), maxLines = 1,
                                style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(if (failed.reason == FileAttachReason.NoPermission)
                                R.string.message_attach_access_denied else R.string.message_attach_unreadable),
                                style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { onRemove(failed.source) }, enabled = progress == null) {
                            Text(stringResource(R.string.message_attach_remove))
                        }
                    }
                }
            }
            TextButton(onClick = onRetry, enabled = progress == null) {
                Text(stringResource(R.string.message_attach_retry))
            }
        }
    }
}
