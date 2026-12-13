package com.niki914.zafiro.app.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.uikit.infra.shape.G2FieldShape
import com.niki914.zafiro.api.AgentManager
import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationRepo
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.ui.content.InputLiquidDialog
import com.niki914.zafiro.app.ui.model.home.BookmarkRepository
import com.niki914.zafiro.app.ui.model.home.TurnBookmark
import com.niki914.zafiro.app.ui.nav.BrowserWorkbenchPage
import com.niki914.zafiro.app.ui.nav.ConversationHistoryPage
import com.niki914.zafiro.app.ui.nav.ProjectWorkbenchPage
import com.niki914.zafiro.app.ui.nav.SettingsHomePage
import com.niki914.zafiro.app.ui.nav.ZafiroPage
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.service.requireService
import java.util.Calendar
import kotlinx.coroutines.launch

class DrawerController(private val openDrawer: () -> Unit) {
    fun open() = openDrawer()
}

val LocalDrawerController = staticCompositionLocalOf<DrawerController?> { null }

@Composable
internal fun NavigationSidebar(
    selectedPage: ZafiroPage,
    activeConversationId: String?,
    pinned: List<ConversationSummary>,
    recent: List<ConversationSummary>,
    browserPending: Boolean,
    bookmarks: List<TurnBookmark> = emptyList(),
    onOpenBookmark: (TurnBookmark) -> Unit = {},
    onNewConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onOpenPage: (ZafiroPage) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    var collapsedGroups by rememberSaveable { mutableStateOf(intArrayOf()) }
    var menuTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    var renaming by remember { mutableStateOf<ConversationSummary?>(null) }
    var renameText by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val manager = remember { requireService<AgentManager>() }
    val tasks by manager.activeStates.collectAsState()
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxHeight(), color = colors.surface) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.ui_drawer_title),
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                onDismiss?.let { dismiss ->
                    IconButton(onClick = dismiss) {
                        Icon(Icons.Default.Close, stringResource(R.string.ui_drawer_close))
                    }
                }
            }
            Button(onClick = onNewConversation, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_drawer_new_conversation))
            }
            if (bookmarks.isNotEmpty()) {
                SidebarHeading(stringResource(R.string.quickwin_bookmarks))
                bookmarks.take(5).forEach { bookmark ->
                    SidebarRow(
                        label = bookmark.snippet.ifBlank { bookmark.title },
                        selected = false,
                        onClick = { onOpenBookmark(bookmark) },
                        trailing = {
                            IconButton(onClick = { BookmarkRepository.remove(bookmark) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, stringResource(R.string.quickwin_bookmark_remove), Modifier.size(16.dp))
                            }
                        },
                    )
                }
            }
            SidebarRow(
                label = stringResource(R.string.ui_drawer_history),
                icon = Icons.Default.History,
                selected = selectedPage == ConversationHistoryPage,
                onClick = { onOpenPage(ConversationHistoryPage) },
            )
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val running = tasks.entries.filter { it.value !is AgentState.Idle }
                items(running, key = { "active-task-${it.key}" }) { (id, status) ->
                    val title = (pinned + recent).firstOrNull { id in it.versionIds }?.title
                        ?.let(ConversationFormatter::sanitizeDisplayTitle)?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.ui_drawer_untitled)
                    val phase = stringResource(if (status is AgentState.WaitingApproval)
                        R.string.agent_resident_title_waiting_approval else R.string.chat_composer_working)
                    SidebarRow(
                        label = "$phase · $title",
                        selected = id == activeConversationId,
                        onClick = { onSelectConversation(id) },
                    )
                }

                if (pinned.isNotEmpty()) {
                    item(key = "pins") { SidebarHeading(stringResource(R.string.ui_history_search_pinned)) }
                    items(pinned, key = { it.rootId }) { conversation ->
                        SidebarConversation(conversation, activeConversationId, true, onSelectConversation,
                            onMenu = { menuTarget = conversation })
                    }
                }
                if (recent.isNotEmpty() || pinned.isEmpty()) {
                    item(key = "recent") { SidebarHeading(stringResource(R.string.ui_drawer_recent)) }
                }
                if (recent.isEmpty() && pinned.isEmpty()) item {
                    Text(
                        stringResource(R.string.ui_drawer_recent_empty),
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                val midnight = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val today = midnight.timeInMillis
                midnight.add(Calendar.DAY_OF_YEAR, -1)
                val yesterday = midnight.timeInMillis
                val groups = listOf(
                    R.string.qw_drawer_today to recent.filter { it.updatedAt >= today },
                    R.string.qw_drawer_yesterday to recent.filter { it.updatedAt in yesterday until today },
                    R.string.qw_drawer_older to recent.filter { it.updatedAt < yesterday },
                )
                for ((label, entries) in groups) {
                    if (entries.isEmpty()) continue
                    item(key = "date-$label") {
                        Button(onClick = {
                            collapsedGroups = if (label in collapsedGroups) collapsedGroups.filterNot { it == label }.toIntArray()
                            else collapsedGroups + label
                        }) { Text(stringResource(label)) }
                    }
                    val visible = if (label !in collapsedGroups) entries else entries.filter { activeConversationId != null && activeConversationId in it.versionIds }
                    items(visible, key = { it.rootId }) { conversation ->
                        SidebarConversation(conversation, activeConversationId, false, onSelectConversation,
                            onMenu = { menuTarget = conversation })
                    }
                }
                item {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant)
                    SidebarRow(
                        label = stringResource(R.string.project_title),
                        icon = Icons.Default.Folder,
                        selected = selectedPage == ProjectWorkbenchPage,
                        onClick = { onOpenPage(ProjectWorkbenchPage) },
                    )
                    SidebarRow(
                        label = stringResource(if (browserPending) R.string.ui_drawer_browser_pending else R.string.browser_title),
                        icon = Icons.Default.Language,
                        selected = selectedPage == BrowserWorkbenchPage,
                        unread = browserPending,
                        onClick = { onOpenPage(BrowserWorkbenchPage) },
                    )
                }
            }
            menuTarget?.let { target ->
                val pinnedNow = pinned.any { it.rootId == target.rootId }
                OptionSheet(
                    visible = true,
                    title = ConversationFormatter.sanitizeDisplayTitle(target.title)
                        .ifBlank { stringResource(R.string.ui_drawer_untitled) },
                    onDismissRequest = { menuTarget = null },
                ) { dismissThen ->
                    if (target.versionIds.size > 1) {
                        Text(
                            stringResource(R.string.quickwin_sidebar_group_hint, target.versionIds.size),
                            Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    OptionRow(
                        title = stringResource(if (pinnedNow) R.string.ui_conversation_action_unpin else R.string.ui_conversation_action_pin),
                        onClick = {
                            dismissThen {
                                scope.launch {
                                    runCatching {
                                        XRepo.setConversationPinned(target.rootId, !pinnedNow)
                                        target.versionIds.filter { it != target.rootId }
                                            .forEach { XRepo.setConversationPinned(it, false) }
                                    }.onFailure { notice = R.string.library_failed }
                                }
                            }
                        },
                    )
                    OptionRow(
                        title = stringResource(R.string.ui_conversation_action_rename),
                        onClick = { dismissThen { renameText = target.title; renaming = target } },
                    )
                    OptionRow(
                        title = stringResource(R.string.ui_history_manage),
                        onClick = { dismissThen { onOpenPage(ConversationHistoryPage) } },
                    )
                }
            }
            renaming?.let { target ->
                InputLiquidDialog(
                    visible = true,
                    onDismissRequest = { renaming = null },
                    title = stringResource(R.string.ui_conversation_rename_dialog_title),
                    value = renameText,
                    onValueChange = { renameText = it },
                    placeholder = stringResource(R.string.ui_conversation_rename_dialog_hint),
                    hint = stringResource(R.string.quickwin_sidebar_group_hint, target.versionIds.size),
                    positiveButtonText = stringResource(R.string.ui_conversation_rename_dialog_confirm),
                    positiveEnabled = renameText.isNotBlank(),
                    onPositiveClick = {
                        val title = renameText.trim()
                        renaming = null
                        scope.launch {
                            runCatching { ConversationRepo.renameConversation(target.rootId, title) }
                                .onFailure { notice = R.string.library_failed }
                        }
                    },
                )
            }
            notice?.let { res ->
                Text(stringResource(res), Modifier.padding(horizontal = 10.dp), color = colors.error,
                    style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(color = colors.outlineVariant)
            SidebarRow(
                label = stringResource(R.string.ui_drawer_settings),
                icon = Icons.Default.Settings,
                selected = selectedPage == SettingsHomePage,
                onClick = { onOpenPage(SettingsHomePage) },
            )
        }
    }
}

@Composable
private fun SidebarRow(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean,
    unread: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(G2FieldShape(16.dp))
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
        Text(
            label, Modifier.weight(1f),
            style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (selected) colors.onSecondaryContainer else colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (unread) Box(Modifier.size(6.dp).background(colors.primary, RoundedCornerShape(50)))
        trailing?.invoke()
    }
}

@Composable
private fun SidebarHeading(label: String) {
    Text(
        text = label,
        modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun SidebarConversation(
    row: ConversationSummary,
    activeId: String?,
    pinned: Boolean,
    onSelect: (String) -> Unit,
    onMenu: (() -> Unit)? = null,
) {
    val title = ConversationFormatter.sanitizeDisplayTitle(row.title)
        .ifBlank { stringResource(R.string.ui_drawer_untitled) }
    val active = activeId != null && activeId in row.versionIds
    SidebarRow(
        label = title,
        icon = if (pinned) Icons.Default.PushPin else null,
        selected = active,
        unread = row.hasUnread,
        onClick = { onSelect(activeId?.takeIf { it in row.versionIds } ?: row.id) },
        onLongClick = onMenu,
        trailing = onMenu?.let { menu ->
            {
                IconButton(onClick = menu, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, stringResource(R.string.ui_conversation_more), Modifier.size(18.dp))
                }
            }
        },
    )
}
