package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.shape.G2CardShape
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.home.ModelEntry
import com.niki914.zafiro.app.ui.model.home.StartContent

@Composable
internal fun HomeStartContent(
    content: StartContent,
    entry: ModelEntry,
    onModelClick: () -> Unit,
    onPhotosClick: () -> Unit,
    onProjectFilesClick: (() -> Unit)? = null,
    onFilesClick: () -> Unit,
    onEdit: () -> Unit,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (content == StartContent.Hidden) return
    val colors = MaterialTheme.colorScheme
    val title = when (content) {
        StartContent.Model -> when (entry) {
            ModelEntry.Retry -> R.string.start_load_failed
            ModelEntry.Choose -> R.string.start_choose
            else -> R.string.start_setup
        }
        StartContent.Resume -> R.string.start_draft
        StartContent.Attachments, StartContent.Photos -> R.string.start_attached
        else -> R.string.start_title
    }
    Column(
        modifier = modifier.padding(vertical = 18.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier.size(72.dp).background(
                Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.16f), colors.tertiary.copy(alpha = 0.06f))),
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_launcher_monochrome),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(72.dp),
            )
        }
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        when (content) {
            StartContent.Shortcuts -> {
                val plan = stringResource(R.string.start_plan_prompt)
                Column(
                    Modifier.widthIn(max = 360.dp).fillMaxWidth()
                        .clip(G2CardShape(24.dp)).background(colors.surfaceContainerLow),
                ) {
                    if (onProjectFilesClick != null) {
                        StarterRow(Icons.Outlined.Image, stringResource(R.string.qw_project_files), onProjectFilesClick)
                    } else {
                        StarterRow(Icons.Outlined.Image, stringResource(R.string.start_photos), onPhotosClick)
                    }
                    StarterDivider()
                    StarterRow(Icons.Outlined.Description, stringResource(R.string.start_files), onFilesClick)
                    StarterDivider()
                    StarterRow(Icons.Outlined.TaskAlt, stringResource(R.string.start_plan)) { onInsert(plan) }
                }
            }
            StartContent.Model -> {
                val action = when (entry) {
                    ModelEntry.Retry -> R.string.start_retry
                    ModelEntry.Choose -> R.string.ui_onboard_configure_model_catalog_open
                    else -> R.string.chat_composer_setup_model
                }
                Button(onClick = onModelClick) { Text(stringResource(action)) }
            }
            StartContent.Photos, StartContent.Attachments -> {
                val prompt = stringResource(
                    if (content == StartContent.Photos) R.string.start_photo_prompt else R.string.start_files_prompt,
                )
                Button(onClick = { onInsert(prompt) }) { Text(stringResource(R.string.start_summarize)) }
            }
            StartContent.Resume -> Button(onClick = onEdit) { Text(stringResource(R.string.start_resume)) }
            StartContent.Hidden -> Unit
        }
    }
}

@Composable
private fun StarterDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

@Composable
private fun StarterRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
        Text(label, Modifier.weight(1f), color = colors.onSurface, style = MaterialTheme.typography.bodyLarge)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
