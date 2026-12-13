package com.niki914.zafiro.app.ui.content.composer

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Checkbox
import com.niki914.uikit.infra.LiquidDialog
import com.niki914.zafiro.app.ui.model.home.personalMatches
import com.niki914.zafiro.app.ui.model.home.validPersonalPromptName
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.niki914.zafiro.app.ui.model.home.HomeChatIntent
import com.niki914.zafiro.app.ui.model.home.SlashEdit
import com.niki914.zafiro.app.ui.model.home.activeMention
import com.niki914.zafiro.app.ui.model.home.mentionRange
import com.niki914.zafiro.app.ui.model.home.sameMentionAnchor
import com.niki914.zafiro.app.ui.model.home.activeSlash
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import com.niki914.zafiro.app.ui.model.home.HomeTurnTiming
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.niki914.uikit.infra.component.LiquidTextField
import com.niki914.uikit.infra.shape.G2CapsuleShape
import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.TurnOutcome
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.content.workspaceName
import com.niki914.zafiro.business.files.WorkspaceAccess
import com.niki914.zafiro.app.ui.model.home.ComposerAction
import com.niki914.zafiro.app.ui.model.home.HomeChatUiState
import com.niki914.zafiro.app.ui.model.home.ModelEntry

@Composable
internal fun LiquidChatComposer(
    state: HomeChatUiState,
    onValueChange: (String) -> Unit,
    onSlashIntent: ((HomeChatIntent) -> Unit)? = null,
    slashAvailable: Boolean = false,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onAttachClick: () -> Unit,
    onModelClick: () -> Unit,
    onWorkspaceClick: () -> Unit,
    onTaskOptionsClick: () -> Unit,
    onContextClick: () -> Unit,
    modelSelector: (@Composable () -> Unit)?,
    backdrop: Backdrop,
    inputModifier: Modifier,
    modifier: Modifier = Modifier,
    onPrepareRecovery: () -> Unit = {},
    onRestoreClearedDraft: (Long) -> Unit = {},
) {
    var fieldFocused by remember { mutableStateOf(false) }
    val slash = state.activeSlash()
    val canShowSlash = slashAvailable && fieldFocused && state.personalPromptEditor == null
    LaunchedEffect(canShowSlash, state.pendingApproval, state.isLoadingConversation, state.slashEdit) {
        if (!canShowSlash || state.pendingApproval != null || state.isLoadingConversation) {
            state.slashEdit?.let { onSlashIntent?.invoke(HomeChatIntent.DismissSlash(it)) }
        }
    }
    val visibleSlash = slash.takeIf { canShowSlash && onSlashIntent != null }
    val mention = state.activeMention()?.takeIf { canShowSlash && onSlashIntent != null }
    val mentionPanel = state.projectMention?.takeIf { panel ->
        panel.owner.belongsTo(state) && mention?.let(panel.owner::sameMentionAnchor) == true
    }
    LaunchedEffect(mention, mentionPanel) {
        if (mention != null && mention.workspacePath != null && mentionPanel == null) {
            onSlashIntent?.invoke(HomeChatIntent.BrowseMention(mention, ""))
        }
    }
    BackHandler(visibleSlash != null || mention != null) {
        (visibleSlash ?: mention)?.let { onSlashIntent?.invoke(HomeChatIntent.DismissSlash(it)) }
    }
    val editor = state.personalPromptEditor
    if (editor != null && state.pendingApproval == null && !state.isLoadingConversation) {
        val title = stringResource(R.string.personal_prompt_new)
        LiquidDialog(
            visible = true,
            onDismissRequest = { onSlashIntent?.invoke(HomeChatIntent.ClosePersonalPrompt) },
            accessibilityPaneTitle = title,
            title = { Text(title) },
        ) {
            Column {
                OutlinedTextField(editor.name, { onSlashIntent?.invoke(HomeChatIntent.EditPersonalPrompt(editor.copy(name = it))) },
                    singleLine = true, label = { Text(stringResource(R.string.personal_prompt_name)) })
                OutlinedTextField(editor.body, { onSlashIntent?.invoke(HomeChatIntent.EditPersonalPrompt(editor.copy(body = it))) },
                    maxLines = 5, label = { Text(stringResource(R.string.personal_prompt_body)) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(editor.pinned, { onSlashIntent?.invoke(HomeChatIntent.EditPersonalPrompt(editor.copy(pinned = it))) })
                    Text(stringResource(R.string.personal_prompt_pin))
                }
                TextButton(onClick = { onSlashIntent?.invoke(HomeChatIntent.SavePersonalPrompt) },
                    enabled = validPersonalPromptName(editor.name) && editor.body.isNotBlank()) {
                    Text(stringResource(R.string.personal_prompt_save))
                }
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val options = state.turnOptions
    val projectName = state.workspacePath?.let(::workspaceName)
    val workspaceIssue = when {
        state.isResolvingWorkspace || (projectName != null && state.workspaceAccess == null) ->
            stringResource(R.string.workspace_checking_short)
        state.workspaceAccess == WorkspaceAccess.PermissionRequired ->
            stringResource(R.string.workspace_permission_short)
        state.workspaceAccess == WorkspaceAccess.Unavailable ->
            stringResource(R.string.workspace_directory_unavailable)
        else -> null
    }
    val active = options.workflowEnabled || options.reasoningGuideEnabled
    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val modelWidth = (if (options.reasoningEffort != null) 120.dp else 104.dp) * fontScale.coerceIn(1f, 1.5f)
            val projectWidth = (maxWidth - modelWidth - ContextButtonMaxWidth - 48.dp).coerceAtMost(136.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (modelSelector != null) modelSelector() else TextButton(onClick = onModelClick) {
                        Text(state.displayConfig?.name ?: stringResource(R.string.chat_composer_setup_model))
                    }
                }
                WorkspaceButton(projectName, workspaceIssue, projectWidth, onWorkspaceClick)
                IconButton(onClick = onTaskOptionsClick) {
                    Icon(
                        Icons.Outlined.Tune,
                        contentDescription = stringResource(
                            if (active) R.string.ui_home_task_options_active else R.string.ui_home_task_options,
                        ),
                        tint = if (active) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(21.dp),
                    )
                }
                ContextButton(state.contextUsage?.usedTokens, state.contextProgress, onContextClick)
            }
        }
        val task = state.taskStatus
        val outcome = (task as? AgentState.Idle)?.lastOutcome
        val status = when (task) {
            is AgentState.WaitingApproval -> stringResource(R.string.agent_resident_title_waiting_approval)
            is AgentState.ToolRunning -> stringResource(R.string.quickwin_tool_running)
            AgentState.Stopping -> stringResource(R.string.batch06_stopping)
            is AgentState.Generating -> stringResource(if (task.text == null) R.string.quickwin_waiting else R.string.quickwin_output)
            is AgentState.Thinking -> stringResource(R.string.quickwin_thinking)
            is AgentState.Idle -> when (outcome) {
                TurnOutcome.Completed -> stringResource(R.string.batch06_completed)
                TurnOutcome.Interrupted -> stringResource(R.string.batch06_interrupted)
                TurnOutcome.Failed -> stringResource(R.string.agent_resident_title_failed)
                TurnOutcome.Unknown -> stringResource(R.string.batch06_unknown)
                null -> null
            }
        }
        if (!state.isLoadingConversation && (status != null || workspaceIssue != null)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (status != null) TaskStatusText(status, Modifier.weight(1f))
                if (workspaceIssue != null) {
                    val issueModifier = if (status == null) Modifier else Modifier.weight(1f, fill = false)
                    TaskStatusText(workspaceIssue, issueModifier)
                }
                if (status != null) state.turnTiming?.let { timing ->
                    key(timing.startedAt) { TurnElapsedText(timing) }
                }
            }
        }
        if (!state.isLoadingConversation && outcome in setOf(TurnOutcome.Unknown, TurnOutcome.Interrupted)) {
            Text(
                text = stringResource(R.string.batch06_recovery_hint),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            TextButton(onClick = onPrepareRecovery) { Text(stringResource(R.string.batch06_recovery_action)) }
        }
        val clearedDraftToken = state.clearedDraftToken
        if (!state.isLoadingConversation && state.input.isEmpty() && clearedDraftToken != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TaskStatusText(stringResource(R.string.chat_draft_cleared), Modifier.weight(1f))
                TextButton(onClick = { onRestoreClearedDraft(clearedDraftToken) }) {
                    Text(stringResource(R.string.chat_draft_restore), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            IconButton(onClick = onAttachClick, enabled = !state.isLoadingConversation && state.attachmentImport == null, modifier = Modifier.padding(bottom = 2.dp).size(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.message_attach_title))
            }
            Column(Modifier.weight(1f).padding(end = 6.dp)) {
                if (visibleSlash != null) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.slash_heading), Modifier.padding(horizontal = 12.dp),
                            style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { onSlashIntent?.invoke(HomeChatIntent.OpenPersonalPrompt) }, enabled = state.personalPromptsLoaded) {
                            Text(stringResource(R.string.personal_prompt_new))
                        }
                        for (prompt in state.personalMatches(visibleSlash)) {
                            TextButton(onClick = { onSlashIntent?.invoke(HomeChatIntent.ChoosePersonalPrompt(visibleSlash, prompt)) }) {
                                Text(if (prompt.pinned) stringResource(R.string.personal_prompt_pinned, prompt.name) else "/${prompt.name}")
                            }
                        }
                        for (template in visibleSlash.matches) {
                            val body = stringResource(template.bodyRes)
                            TextButton(onClick = {
                                onSlashIntent?.invoke(HomeChatIntent.ChooseSlash(visibleSlash, template, body))
                            }) {
                                Text(stringResource(R.string.slash_item, template.token, stringResource(template.titleRes)))
                            }
                        }
                    }
                }
                if (mention != null) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        val directory = mentionPanel?.directory.orEmpty()
                        val entries = mentionPanel?.entries
                        val query = mention.mentionRange()?.let { mention.value.text.substring(it).drop(1) }.orEmpty()
                        val matches = entries.orEmpty().filter { it.name.contains(query, ignoreCase = true) }
                        val info = when {
                            mention.workspacePath == null -> R.string.mention_bind
                            mentionPanel?.missing == true -> R.string.mention_missing
                            mentionPanel?.unavailable == true -> R.string.mention_unavailable
                            entries == null -> R.string.mention_loading
                            entries.isEmpty() -> R.string.mention_empty
                            matches.isEmpty() -> R.string.mention_no_match
                            else -> null
                        }
                        Text(stringResource(R.string.mention_folder, directory.ifEmpty { "/" }),
                            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium)
                        if (directory.isNotEmpty()) {
                            TextButton(onClick = {
                                onSlashIntent?.invoke(HomeChatIntent.BrowseMention(mention, directory.substringBeforeLast('/', "")))
                            }) { Text(stringResource(R.string.mention_up)) }
                        }
                        if (info != null) Text(stringResource(info), Modifier.padding(horizontal = 12.dp))
                        for (entry in matches.take(24)) {
                            TextButton(onClick = {
                                onSlashIntent?.invoke(if (entry.directory) HomeChatIntent.BrowseMention(mention, entry.path)
                                    else HomeChatIntent.PickMention(mention, entry.path))
                            }) { Text(if (entry.directory) stringResource(R.string.mention_directory, entry.name) else entry.name) }
                        }
                        if (matches.size > 24) Text(stringResource(R.string.mention_more), Modifier.padding(horizontal = 12.dp))
                    }
                }
                LiquidTextField(
                    value = state.input,
                    onValueChange = onValueChange,
                    editingValue = if (onSlashIntent == null) null else state.slashEdit
                        ?.takeIf { it.belongsTo(state) && it.value.text == state.input }?.value
                        ?: if (onSlashIntent != null) TextFieldValue(state.input, TextRange(state.input.length)) else null,
                    onEditingChange = onSlashIntent?.let { dispatch ->
                        { next: TextFieldValue ->
                            dispatch(HomeChatIntent.EditSlashField(
                                SlashEdit(next, state.draftEpoch, state.currentConversationId, state.workspacePath),
                                canShowSlash,
                            ))
                        }
                    },
                    placeholder = stringResource(R.string.start_placeholder),
                    maxLines = 5,
                    backdrop = backdrop,
                    modifier = inputModifier.onFocusChanged { fieldFocused = it.isFocused },
                )
            }
            ComposerButton(
                action = state.composerAction,
                entry = state.modelEntry,
                onVoice = onVoiceClick,
                onModel = onModelClick,
                onSend = onSendClick,
                onStop = onStopClick,
            )
        }
    }
}

@Composable
private fun TurnElapsedText(timing: HomeTurnTiming) {
    val view = LocalView.current
    val seconds by produceState<Long?>(null, timing, view) {
        value = timing.finishedAt?.let { (it - timing.startedAt) / 1000 }
        if (timing.finishedAt == null) {
            view.findViewTreeLifecycleOwner()?.lifecycle?.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    val elapsed = SystemClock.elapsedRealtime() - timing.startedAt
                    value = elapsed / 1000
                    delay(1000 - elapsed % 1000)
                }
            }
        }
    }
    val total = seconds ?: return
    val duration = if (total >= 3600) {
        stringResource(R.string.quickwin_hours_minutes, total / 3600, total / 60 % 60)
    } else {
        stringResource(R.string.quickwin_minutes_seconds, total / 60, total % 60)
    }
    Text(
        text = stringResource(R.string.quickwin_elapsed, duration),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 144.dp),
    )
}

@Composable
private fun TaskStatusText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun WorkspaceButton(name: String?, issue: String?, maxWidth: Dp, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val title = if (name == null) stringResource(R.string.ui_home_workspace_title)
        else stringResource(R.string.workspace_name, name)
    val status = issue ?: stringResource(
        if (name == null) R.string.ui_home_workspace_none else R.string.workspace_ready,
    )
    val semantics = Modifier.semantics {
        contentDescription = title
        stateDescription = status
    }
    if (name == null || maxWidth < 76.dp) {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp).then(semantics)) {
            Icon(
                Icons.Outlined.Folder, null,
                tint = if (name == null) colors.onSurfaceVariant else colors.primary,
                modifier = Modifier.size(21.dp),
            )
        }
        return
    }

    val shape = G2CapsuleShape()
    Row(
        modifier = Modifier.widthIn(min = 48.dp, max = maxWidth)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(semantics)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.background(colors.surfaceContainerHigh, shape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Folder, null, tint = colors.primary, modifier = Modifier.size(18.dp))
            Text(
                text = name,
                color = colors.onSurface,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun ComposerButton(
    action: ComposerAction,
    entry: ModelEntry,
    onVoice: () -> Unit,
    onModel: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when (action) {
            ComposerAction.Dictate -> colors.surfaceContainerHigh
            ComposerAction.Stop, ComposerAction.Stopping -> colors.error
            else -> colors.primary
        },
        label = "composerAction",
    )
    val ink = when (action) {
        ComposerAction.Dictate -> colors.onSurface
        ComposerAction.Stop, ComposerAction.Stopping -> colors.onError
        else -> colors.onPrimary
    }
    val click = when (action) {
        ComposerAction.Send -> onSend
        ComposerAction.Stop -> onStop
        ComposerAction.ResolveModel -> onModel
        ComposerAction.Dictate -> onVoice
        ComposerAction.Wait, ComposerAction.Stopping -> null
    }
    FilledIconButton(
        onClick = { click?.invoke() },
        enabled = click != null,
        modifier = Modifier.padding(bottom = 2.dp).size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = ink),
    ) {
        when (action) {
            ComposerAction.Dictate -> Icon(Icons.Default.Mic, stringResource(R.string.ui_voice_input))
            ComposerAction.Send -> Icon(painterResource(R.drawable.ic_arrow_up), stringResource(R.string.ui_home_send_action))
            ComposerAction.Stop -> Icon(Icons.Default.Stop, stringResource(R.string.ui_home_stop_action))
            ComposerAction.Stopping, ComposerAction.Wait -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            ComposerAction.ResolveModel -> when (entry) {
                ModelEntry.Retry -> Icon(Icons.Default.Refresh, stringResource(R.string.start_retry))
                ModelEntry.Setup -> Icon(Icons.Default.Settings, stringResource(R.string.chat_composer_setup_model))
                else -> Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.ui_onboard_configure_model_catalog_open))
            }
        }
    }
}

private val ContextButtonMaxWidth = 94.dp

@Composable
private fun ContextButton(tokens: Long?, progress: Float?, onClick: () -> Unit) {
    val title = stringResource(R.string.chat_context_title)
    val description = tokens?.let { stringResource(R.string.chat_context_token_count, it) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = title
                if (description != null) stateDescription = description
            }
            .heightIn(min = 48.dp).widthIn(min = 48.dp, max = ContextButtonMaxWidth).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (progress == null || !progress.isFinite()) {
            Icon(Icons.Outlined.DataUsage, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
        } else {
            Canvas(Modifier.size(20.dp)) {
                drawContextRing(progress, if (progress >= 0.9f) colors.error else colors.primary)
            }
        }
        if (tokens != null) {
            Text(
                text = tokens.toString(),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 52.dp).clearAndSetSemantics {},
            )
        }
    }
}

private fun DrawScope.drawContextRing(progress: Float, color: Color) {
    val stroke = 2.dp.toPx()
    val diameter = (size.minDimension - stroke * 2).coerceAtLeast(0f)
    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    val ringSize = Size(diameter, diameter)
    drawArc(color.copy(alpha = 0.24f), -90f, 360f, false, topLeft, ringSize, style = Stroke(stroke))
    if (progress > 0f) {
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, ringSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}
